package com.axd.notificationService.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.axd.notificationService.enums.NotificationProvider;
import com.axd.notificationService.model.ChannelProviderConfig;
import com.axd.notificationService.model.ConfigKey;
import com.axd.notificationService.model.ProviderConfig;
import com.axd.notificationService.model.entity.ConfigEntity;
import com.axd.notificationService.repository.ConfigRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConfigCacheService {

    private final ConfigRepository configRepository;
    private final ObjectMapper objectMapper;

    private volatile Map<String, String> cache = new HashMap<>();

    @PostConstruct
    public void init() {
        seedIfMissing();
        refresh();
    }

    public String get(ConfigKey configKey) {
        return cache.get(buildCacheKey(configKey.getGroup(), configKey.getKey()));
    }

    public <T> T get(ConfigKey configKey, Class<T> objectClass) throws JsonProcessingException {
        String value = get(configKey);
        return objectMapper.readValue(value, objectClass);
    }

    public synchronized void refresh() {
        log.info("Refreshing config cache...");

        Map<String, String> freshCache = new HashMap<>();

        List<ConfigEntity> configs = configRepository.findAll();
        for (ConfigEntity config : configs) {
            String cacheKey = buildCacheKey(config.getGroup(), config.getKey());
            freshCache.put(cacheKey, config.getValue());
        }


        cache = freshCache;

        log.info("Config cache refreshed. Total entries: {}", cache.size());
    }

    private void seedIfMissing() {
        seed(ConfigKey.EMAIL_PROVIDER_CONFIG, List.of(
                new ProviderConfig(NotificationProvider.AWS_SES, true, 1)
        ));
        seed(ConfigKey.SMS_PROVIDER_CONFIG, List.of(
                new ProviderConfig(NotificationProvider.TWILIO_SMS, true, 1),
                new ProviderConfig(NotificationProvider.AWS_SNS, true, 2)
        ));
        seed(ConfigKey.WHATSAPP_PROVIDER_CONFIG, List.of(
                new ProviderConfig(NotificationProvider.TWILIO_WHATSAPP, true, 1)
        ));
    }

    private void seed(ConfigKey configKey, List<ProviderConfig> providers) {
        if (configRepository.findByGroupAndKey(configKey.getGroup(), configKey.getKey()).isPresent()) {
            return;
        }

        ConfigEntity entity = new ConfigEntity();
        entity.setGroup(configKey.getGroup());
        entity.setKey(configKey.getKey());
        try {
            entity.setValue(objectMapper.writeValueAsString(new ChannelProviderConfig(providers)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to seed provider config " + configKey.name(), e);
        }
        configRepository.save(entity);
        log.info("Seeded provider config {}.{}", configKey.getGroup(), configKey.getKey());
    }

    private String buildCacheKey(String group, String key) {
        return group + "." + key;
    }
}
