package com.lzh.service;

import com.lzh.mapper.NotificationStreamMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationStreamTest {
    @Test void connectionsAreBoundedAndRevokedSessionsAreRemoved() {
        var mapper=mock(NotificationStreamMapper.class);
        var redis=mock(StringRedisTemplate.class,RETURNS_DEEP_STUBS);
        var service=new NotificationStreamService(mapper,redis);
        for(int i=0;i<3;i++) service.connect(7,"token"+i);
        assertThrows(ResponseStatusException.class,()->service.connect(7,"extra"));
        when(mapper.active(7)).thenReturn(true);
        when(mapper.state(7)).thenReturn(Map.of("lastMessageId",12L,"unreadCount",1L));
        service.publish();
        assertDoesNotThrow(()->service.connect(7,"new"));
        verify(mapper,times(1)).state(7);
    }
}
