package com.cjsq.chat.config;

import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 启用 @Async，供 UserRefDatasetService.syncUserDatasetLabelsToDify 等异步方法使用。
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {

    @Bean("chatStreamExecutor")
    public Executor chatStreamExecutor(
            @Value("${app.async.chat-stream.core-pool-size:10}") int corePoolSize,
            @Value("${app.async.chat-stream.max-pool-size:50}") int maxPoolSize,
            @Value("${app.async.chat-stream.queue-capacity:500}") int queueCapacity,
            @Value("${app.async.chat-stream.keep-alive-seconds:60}") int keepAliveSeconds,
            @Value("${app.async.chat-stream.thread-name-prefix:chat-stream-}") String threadNamePrefix) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setKeepAliveSeconds(keepAliveSeconds);
        executor.setThreadNamePrefix(threadNamePrefix);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
    
    @Bean("datasetUploadTaskExecutor")
    public Executor datasetUploadTaskExecutor(
            @Value("${app.dataset-upload.scheduler.max-concurrent-users:4}") int maxConcurrentUsers) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        int poolSize = Math.max(1, maxConcurrentUsers);
        executor.setCorePoolSize(poolSize);
        executor.setMaxPoolSize(poolSize);
        executor.setQueueCapacity(poolSize * 4);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("dataset-upload-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
    
    @Bean("crawlTaskExecutor")
    public Executor crawlTaskExecutor(
            @Value("${app.crawl.scheduler.max-concurrent-tasks:4}") int maxConcurrentTasks) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        int poolSize = Math.max(1, maxConcurrentTasks);
        executor.setCorePoolSize(poolSize);
        executor.setMaxPoolSize(poolSize);
        executor.setQueueCapacity(poolSize * 4);
        executor.setKeepAliveSeconds(60);
        executor.setThreadNamePrefix("crawl-task-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
