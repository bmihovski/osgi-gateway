package com.boyan.rest;

import com.sun.net.httpserver.HttpServer;
import java.util.concurrent.atomic.AtomicReference;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

public class RestActivator implements BundleActivator {
  private HttpServer server;
  private MqttClient mqttClient;
  private final AtomicReference<String> latestTemparature = new AtomicReference<>("unknown");

  @Override
  public void start(BundleContext context) throws Exception {
    mqttClient = new MqttClient("tcp://localhost:1883", "rest-api");
    mqttClient.connect();
    mqttClient.subscribe("building/temperature", (topic, message) -> {});
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    // TODO Auto-generated method stub
    throw new UnsupportedOperationException("Unimplemented method 'stop'");
  }
}
