package com.lzh.service;

import com.lzh.mapper.NotificationStreamMapper;
import com.lzh.utils.RedisConstants;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** 在线连接只传递计数和消息游标；历史通知始终从持久化接口补查。 */
@Service
public class NotificationStreamService {
    private record Connection(String token,SseEmitter emitter) {}
    private final Map<Long,Set<Connection>> connections=new ConcurrentHashMap<>();
    private final NotificationStreamMapper mapper;
    private final StringRedisTemplate redis;

    public NotificationStreamService(NotificationStreamMapper mapper,StringRedisTemplate redis) {
        this.mapper=mapper; this.redis=redis;
    }

    public synchronized SseEmitter connect(long userId,String token) {
        int count=connections.values().stream().mapToInt(Set::size).sum();
        if (count>=500 || connections.getOrDefault(userId,Set.of()).size()>=3)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"在线连接过多");
        var emitter=new SseEmitter(300_000L);
        var connection=new Connection(token,emitter);
        connections.computeIfAbsent(userId,k->ConcurrentHashMap.newKeySet()).add(connection);
        Runnable remove=()->remove(userId,connection);
        emitter.onCompletion(remove); emitter.onTimeout(remove); emitter.onError(e->remove.run());
        try { emitter.send(SseEmitter.event().name("connected").data("ready")); }
        catch(Exception e){ remove.run(); emitter.complete(); }
        return emitter;
    }

    private void remove(long userId,Connection connection) {
        connections.computeIfPresent(userId,(k,set)->{set.remove(connection);return set.isEmpty()?null:set;});
    }

    /** 同用户多个标签共享一次数据库快照；每次发送前重新检查登录态及账号状态。 */
    @Scheduled(scheduler="notificationStreamScheduler",fixedDelayString="${community.stream.poll-delay-ms:5000}")
    public void publish() {
        connections.forEach((userId,clients)->{
            try {
                boolean active=mapper.active(userId);
                var state=active?mapper.state(userId):Map.of();
                for(var client:clients) {
                    try {
                        Object owner=redis.opsForHash().get(RedisConstants.LOGIN_USER_KEY+client.token(),"id");
                        if (!active || !Long.toString(userId).equals(Objects.toString(owner,""))) {
                            remove(userId,client); client.emitter().complete(); continue;
                        }
                        client.emitter().send(SseEmitter.event().name("notification-state").data(Map.of(
                                "lastMessageId",state.get("lastMessageId").toString(),"unreadCount",state.get("unreadCount"))));
                    } catch(Exception e){remove(userId,client);client.emitter().complete();}
                }
            } catch(Exception e){
                for(var client:clients){remove(userId,client);client.emitter().complete();}
            }
        });
    }
}
