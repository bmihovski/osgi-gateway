package com.boyan.influx;

import java.lang.reflect.Method;
import java.time.Instant;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

public class InfluxActivator implements BundleActivator {
  private Object influxDB;
  private Object writeApi;
  private MqttClient mqttClient;

  @Override
  public void start(BundleContext context) throws Exception {
    // Reflectively load InfluxDB classes to avoid compile-time imports
    Class<?> influxDBClientFactoryCls = Class.forName("com.influxdb.client.InfluxDBClientFactory");
    Method factoryMethod =
        influxDBClientFactoryCls.getMethod(
            "create", String.class, char[].class, String.class, String.class);
    influxDB =
        factoryMethod.invoke(
            null, "http://localhost:8086", "myToken".toCharArray(), "boyan", "telemetry");

    Class<?> writeApiCls = Class.forName("com.influxdb.client.WriteApiBlocking");
    Method getWriteApi = influxDB.getClass().getMethod("getWriteApiBlocking");
    writeApi = getWriteApi.invoke(influxDB);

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
            // Reflectively create Point and write
            Class<?> pointCls = Class.forName("com.influxdb.client.write.Point");
            Method measurementMethod = pointCls.getMethod("measurement", String.class);
            Object pointBuilder = measurementMethod.invoke(null, "temperature");

            Method tagMethod =
                pointBuilder.getClass().getMethod("addTag", String.class, String.class);
            tagMethod.invoke(pointBuilder, "source", "mqtt");

            Method fieldMethod =
                pointBuilder.getClass().getMethod("addField", String.class, Double.TYPE);
            fieldMethod.invoke(pointBuilder, "value", temperature);

            Class<?> instantCls = Instant.class;
            Class<?> writePrecisionCls = Class.forName("com.influxdb.client.domain.WritePrecision");
            Object nsEnum = writePrecisionCls.getField("NS").get(null);

            Method timeMethod =
                pointBuilder.getClass().getMethod("time", instantCls, writePrecisionCls);
            timeMethod.invoke(pointBuilder, Instant.now(), nsEnum);

            Method writePointMethod = writeApi.getClass().getMethod("writePoint", pointCls);
            writePointMethod.invoke(writeApi, pointBuilder);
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
    if (mqttClient != null) {
      mqttClient.disconnect();
    }
    if (writeApi != null) {
      Method closeMethod = writeApi.getClass().getMethod("close");
      closeMethod.invoke(writeApi);
    }
    if (influxDB != null) {
      Method closeMethod = influxDB.getClass().getMethod("close");
      closeMethod.invoke(influxDB);
    }
    System.out.println("[InfluxMetrics] Stopped successfully.");
  }
}
