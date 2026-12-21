package com.kit.hrms.config;

import io.minio.MinioClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class StorageConfig {

    @Bean
    MinioClient minioClient(HrmsProperties properties) {
        HrmsProperties.Storage storage = properties.storage();
        return MinioClient.builder().endpoint(storage.endpoint())
                .credentials(storage.accessKey(), storage.secretKey()).build();
    }
}
