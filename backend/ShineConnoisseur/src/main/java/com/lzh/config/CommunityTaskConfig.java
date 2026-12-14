package com.lzh.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
public class CommunityTaskConfig {
    @Bean
    public ThreadPoolTaskScheduler notificationStreamScheduler() {
        var scheduler=new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1); scheduler.setThreadNamePrefix("notification-stream-");
        return scheduler;
    }
    @Bean
    public ThreadPoolTaskScheduler communityPublishScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("community-publish-");
        return scheduler;
    }
}
