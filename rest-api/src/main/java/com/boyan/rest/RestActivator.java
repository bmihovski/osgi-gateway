package com.boyan.rest;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

import com.sun.net.httpserver.HttpServer;

public class RestActivator implements BundleActivator {
  private HttpServer server;
  private MqttClient mqttClient;
  private final AtomicReference<String> latestTemparature = new AtomicReference<>("unknown");

  @Override
  public void start(BundleContext context) throws Exception {
    mqttClient = new MqttClient("tcp://localhost:1883", "rest-api");
    mqttClient.connect();
    mqttClient.subscribe(
        "building/temperature",
        (topic, message) -> {
          String payload = new String(message.getPayload());
          latestTemparature.set(payload);
          System.out.println("[RestApi] MQTT subscriber started!");
        });
    // Prepare response data
    server = HttpServer.create(new InetSocketAddress(8080), 0);
    server.createContext(
        "/metrics",
        exchange -> {
          String jsonResponse = "{\"temperature\": " + latestTemparature.get() + "}";
          exchange.getResponseHeaders().set("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, jsonResponse.length());
          OutputStream os = exchange.getResponseBody();
          os.write(jsonResponse.getBytes());
          os.close();
        });
    server.start();
    System.out.println("[RestApi] HTTP server started on port 8080.");
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    if (server != null) {
      server.stop(0);
    }
    if (mqttClient != null && mqttClient.isConnected()) {
      mqttClient.disconnect();
    }
    System.out.println("[RestApi] HTTP server stopped.");
  }
}
