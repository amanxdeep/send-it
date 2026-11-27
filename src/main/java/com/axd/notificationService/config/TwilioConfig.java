package com.axd.notificationService.config;

import com.twilio.Twilio;
import com.twilio.http.NetworkHttpClient;
import com.twilio.http.TwilioRestClient;
import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.config.SocketConfig;

@Data
@Configuration
@ConfigurationProperties(prefix = "twilio")
public class TwilioConfig {

    private String accountSid;
    private String authToken;
    private String smsFromNumber;
    private String whatsappFromNumber;
    private int connectionRequestTimeoutMillis = 5000;
    private int connectTimeoutMillis = 5000;
    private int readTimeoutMillis = 10000;

    @PostConstruct
    public void initTwilio() {
        Twilio.init(accountSid, authToken);
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(connectionRequestTimeoutMillis)
                .setConnectTimeout(connectTimeoutMillis)
                .setSocketTimeout(readTimeoutMillis)
                .build();
        SocketConfig socketConfig = SocketConfig.custom()
                .setSoTimeout(readTimeoutMillis)
                .build();
        Twilio.setRestClient(new TwilioRestClient.Builder(accountSid, authToken)
                .httpClient(new NetworkHttpClient(requestConfig, socketConfig))
                .build());
    }
}
