package com.boyan.influx;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;
import java.time.Instant;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

public class InfluxActivator implements BundleActivator {
  private InfluxDBClient influxDB;
  private WriteApiBlocking writeApi;
  private MqttClient mqttClient;

  @Override
  public void start(BundleContext context) throws Exception {
    influxDB =
        InfluxDBClientFactory.create(
            "http://localhost:8086", "myToken".toCharArray(), "boyan", "telemetry");

    writeApi = influxDB.getWriteApiBlocking();

    System.out.println("[InfluxDBClient] Connected to influxDB.");

    mqttClient = new MqttClient("tcp://localhost:1883", "influx-metrics");
    mqttClient.connect();
    System.out.println("[MqttClient] Connected to mqtt broker.");

    mqttClient.subscribe(
        "building/temperature",
        (topic, message) -> {
          String payload = new String(message.getPayload());
          try {
            double temperature = Double.parseDouble(payload);
            Point point =
                Point.measurement("temperature")
                    .addTag("source", "mqtt")
                    .addField("value", temperature)
                    .time(Instant.now(), WritePrecision.NS);
            writeApi.writePoint(point);
            System.out.println("[InfluxMetrics] Wrote temperature: " + temperature);
            // Reflectively create Point and write
          } catch (NumberFormatException e) {
            System.err.println("[InfluxMetrics] Invalid payload: " + payload);
          } catch (Exception e) {
            System.err.println("[InfluxMetrics] Error processing temperature: " + e.getMessage());
          }
        });
    System.out.println("[InfluxMetrics] Subscribed to building/temperature topic.");
    System.out.println("[InfluxMetrics] Started successfully.");
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    if (mqttClient != null && mqttClient.isConnected()) {
      mqttClient.disconnect();
    }
    if (influxDB != null) {
      influxDB.close();
    }
    System.out.println("[InfluxMetrics] Stopped successfully.");
  }
}
