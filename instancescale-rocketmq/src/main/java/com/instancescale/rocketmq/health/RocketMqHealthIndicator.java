package com.instancescale.rocketmq.health;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.util.StringUtils;

import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * 探测 RocketMQ NameServer，以及可选的 Broker TCP 可达性。
 */
public class RocketMqHealthIndicator implements HealthIndicator {

    private final String nameServer;
    private final String broker;
    private final int timeoutMs;

    public RocketMqHealthIndicator(String nameServer) {
        this(nameServer, null, 2000);
    }

    public RocketMqHealthIndicator(String nameServer, String broker) {
        this(nameServer, broker, 2000);
    }

    RocketMqHealthIndicator(String nameServer, int timeoutMs) {
        this(nameServer, null, timeoutMs);
    }

    RocketMqHealthIndicator(String nameServer, String broker, int timeoutMs) {
        this.nameServer = nameServer;
        this.broker = broker;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public Health health() {
        ProbeResult namesrv = probe(nameServer, 9876);
        if (!namesrv.up) {
            Health.Builder down = Health.down().withDetail("reason", namesrv.reason);
            if (namesrv.endpoint != null) {
                down.withDetail("nameServer", namesrv.endpoint);
            }
            return down.build();
        }
        Health.Builder builder = Health.up().withDetail("nameServer", namesrv.endpoint);
        if (StringUtils.hasText(broker)) {
            ProbeResult brokerResult = probe(broker, 10911);
            if (!brokerResult.up) {
                return Health.down()
                        .withDetail("nameServer", namesrv.endpoint)
                        .withDetail("broker", brokerResult.endpoint)
                        .withDetail("reason", brokerResult.reason)
                        .build();
            }
            builder.withDetail("broker", brokerResult.endpoint);
        }
        return builder.build();
    }

    private ProbeResult probe(String endpoint, int defaultPort) {
        if (!StringUtils.hasText(endpoint)) {
            return ProbeResult.down(null, "rocketmq endpoint is blank");
        }
        String first = endpoint.split("[;]")[0].trim();
        String host = first;
        int port = defaultPort;
        int colon = first.lastIndexOf(':');
        if (colon > 0 && colon < first.length() - 1) {
            host = first.substring(0, colon);
            try {
                port = Integer.parseInt(first.substring(colon + 1));
            } catch (NumberFormatException ex) {
                return ProbeResult.down(first, "invalid port");
            }
        }
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            return ProbeResult.up(first);
        } catch (Exception ex) {
            return ProbeResult.down(first, ex.getMessage());
        }
    }

    private record ProbeResult(boolean up, String endpoint, String reason) {
        static ProbeResult up(String endpoint) {
            return new ProbeResult(true, endpoint, null);
        }

        static ProbeResult down(String endpoint, String reason) {
            return new ProbeResult(false, endpoint, reason == null ? "unreachable" : reason);
        }
    }
}
