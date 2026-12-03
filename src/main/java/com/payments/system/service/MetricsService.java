package com.payments.system.service;

import com.payments.system.enums.PaymentStatus;
import com.payments.system.repository.PaymentAttemptRepository;
import com.payments.system.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.AdminClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class MetricsService {

    private static final List<PaymentStatus> CAPTURED =
            List.of(PaymentStatus.SUCCEEDED, PaymentStatus.REFUNDED, PaymentStatus.PARTIAL_REFUNDED);

    private final PaymentRepository payments;
    private final PaymentAttemptRepository attempts;
    private final DataSource dataSource;
    private final StringRedisTemplate redis;
    private final ObjectProvider<KafkaAdmin> kafkaAdmin;

    @Value("${app.kafka.enabled:false}")
    private boolean kafkaEnabled;

    public Map<String, Object> summary(String merchantId) {
        long succeeded = payments.countByMerchantIdAndStatusIn(merchantId, CAPTURED);
        long failed = payments.countByMerchantIdAndStatus(merchantId, PaymentStatus.FAILED);
        long decided = succeeded + failed;

        Map<String, Object> volume = new LinkedHashMap<>();
        for (Object[] row : payments.volumeByCurrency(merchantId, CAPTURED)) volume.put((String) row[0], row[1]);

        Map<String, Object> perPsp = new LinkedHashMap<>();
        for (Object[] row : attempts.countByProvider(merchantId)) perPsp.put(String.valueOf(row[0]), row[1]);

        List<Long> latencies = new ArrayList<>(attempts.recentLatencies(merchantId, PageRequest.of(0, 1000)));
        Collections.sort(latencies);
        Long p95 = latencies.isEmpty() ? null : latencies.get((int) Math.max(0, Math.ceil(latencies.size() * 0.95) - 1));

        Map<String, Object> connectivity = new LinkedHashMap<>();
        connectivity.put("postgres", checkPostgres());
        connectivity.put("redis", checkRedis());
        connectivity.put("kafka", checkKafka());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("successRate", decided == 0 ? null : (double) succeeded / decided);
        out.put("totalPayments", payments.countByMerchantId(merchantId));
        out.put("totalVolumeByCurrency", volume);
        out.put("failoverCount", attempts.countFailovers(merchantId));
        out.put("p95LatencyMs", p95);
        out.put("perPspDistribution", perPsp);
        out.put("connectivity", connectivity);
        return out;
    }

    private String checkPostgres() {
        try (Connection c = dataSource.getConnection()) {
            return c.isValid(2) ? "UP" : "DOWN";
        } catch (Exception e) {
            return "DOWN";
        }
    }

    private String checkRedis() {
        try {
            String pong = redis.execute((RedisCallback<String>) con -> con.ping());
            return "PONG".equalsIgnoreCase(pong) ? "UP" : "DOWN";
        } catch (Exception e) {
            return "DOWN";
        }
    }

    private String checkKafka() {
        if (!kafkaEnabled) return "DISABLED";
        KafkaAdmin admin = kafkaAdmin.getIfAvailable();
        if (admin == null) return "DOWN";
        Map<String, Object> props = new HashMap<>(admin.getConfigurationProperties());
        props.put("request.timeout.ms", 2000);
        props.put("default.api.timeout.ms", 2000);
        try (AdminClient client = AdminClient.create(props)) {
            client.describeCluster().nodes().get(2, TimeUnit.SECONDS);
            return "UP";
        } catch (Exception e) {
            return "DOWN";
        }
    }
}
