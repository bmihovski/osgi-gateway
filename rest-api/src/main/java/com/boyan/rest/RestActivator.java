package com.boyan.rest;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

import com.sun.net.httpserver.HttpServer;

/**
 * OSGi bundle activator that subscribes to MQTT temperature updates and exposes the latest value
 * through a simple HTTP JSON endpoint.
 */
public class RestActivator implements BundleActivator {

  private HttpServer server;
  private MqttClient mqttClient;
  private final AtomicReference<String> latestTemperature = new AtomicReference<>("unknown");

  private final int port;
  private final String mqttUrl;

  public RestActivator() {
    this.port = 8080;
    this.mqttUrl = "tcp://localhost:1883";
  }

  public RestActivator(int port, String mqttUrl) {
    this.port = port;
    this.mqttUrl = mqttUrl;
  }

  // --- factory methods for testability ---
  protected MqttClient createMqttClient(String url) throws Exception {
    return new MqttClient(url, "rest-api");
  }

  protected HttpServer createHttpServer(int port) throws Exception {
    return HttpServer.create(new InetSocketAddress(port), 0);
  }

  protected void handleMqttMessage(String payload) {
    latestTemperature.set(payload);
    System.out.println("[RestApi] Temperature updated: " + payload);
  }

  @Override
  public void start(BundleContext context) throws Exception {
    mqttClient = createMqttClient(mqttUrl);
    mqttClient.connect();

    mqttClient.subscribe(
        "building/temperature",
        (topic, message) -> {
          String payload = new String(message.getPayload());
          handleMqttMessage(payload);
        });

    server = createHttpServer(port);
    server.createContext(
        "/metrics",
        exchange -> {
          String jsonResponse = "{\"temperature\": " + latestTemperature.get() + "}";
          exchange.getResponseHeaders().set("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, jsonResponse.length());
          OutputStream os = exchange.getResponseBody();
          os.write(jsonResponse.getBytes());
          os.close();
        });
    server.start();

    System.out.println("[RestApi] HTTP server started on port " + port);
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    if (server != null) {
      server.stop(0);
    }
    if (mqttClient != null && mqttClient.isConnected()) {
      mqttClient.disconnect();
    }
  }
}
