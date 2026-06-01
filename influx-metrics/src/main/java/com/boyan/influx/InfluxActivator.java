package com.boyan.influx;

import java.time.Instant;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.domain.WritePrecision;
import com.influxdb.client.write.Point;

/**
 * OSGi bundle activator that subscribes to MQTT temperature updates and writes them to InfluxDB.
 */
public class InfluxActivator implements BundleActivator {
  private InfluxDBClient influxDB;

  private MqttClient mqttClient;
  private final String influxUrl;
  private final String mqttUrl;
  private final String token;
  private final String org;
  private final String bucket;

  public InfluxActivator() {
    this.influxUrl = "http://localhost:8086";
    this.mqttUrl = "tcp://localhost:1883";
    this.token = "myToken";
    this.org = "boyan";
    this.bucket = "telemetry";
  }

  public InfluxActivator(
      String influxUrl, String mqttUrl, String token, String org, String bucket) {
    this.influxUrl = influxUrl;
    this.mqttUrl = mqttUrl;
    this.token = token;
    this.org = org;
    this.bucket = bucket;
  }

  protected InfluxDBClient createInfluxDBClient() {
    return InfluxDBClientFactory.create(influxUrl, token.toCharArray(), org, bucket);
  }

  protected MqttClient createMqttClient() throws Exception {
    return new MqttClient(mqttUrl, "influx-metrics");
  }

  @Override
  public void start(BundleContext context) throws Exception {
    WriteApiBlocking writeApi;
    influxDB = createInfluxDBClient();
    if (influxDB == null) {
      System.err.println("[InfluxDBClient] Failed to connect to influxDB.");
      return;
    }

    writeApi = influxDB.getWriteApiBlocking();

    System.out.println("[InfluxDBClient] Connected to influxDB.");

    mqttClient = createMqttClient();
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
