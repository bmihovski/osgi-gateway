package com.boyan.mqtt.gateway;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import com.boyan.temperature.api.TemperatureService;

public class MqttGatewayActivator implements BundleActivator {
  private MqttClient client;
  private Thread publisherThread;

  @Override
  public void start(BundleContext context) throws Exception {
    client = new MqttClient("tcp://localhost:1883", "gateway");
    MqttConnectOptions options = new MqttConnectOptions();
    options.setAutomaticReconnect(true);
    client.connect(options);
    System.out.println("[MqttGateway] Connected to MqttBroker");
    publisherThread =
        Thread.startVirtualThread(
            () -> {
              while (!publisherThread.isInterrupted()) {
                try {
                  ServiceReference<TemperatureService> ref =
                      context.getServiceReference(TemperatureService.class);
                  if (ref != null) {
                    TemperatureService tempService = context.getService(ref);
                    double temp = tempService.getTemperature();
                    String payload = String.format("%.2f", temp);
                    MqttMessage message = new MqttMessage();
                    message.setPayload(payload.getBytes());
                    message.setQos(1);
                    client.publish("building/temperature", message);
                    System.out.println("[MqttGateway] Published: " + payload + " C");
                  } else {
                    System.out.println("[MqttGateway] No TemperatureService available.");
                  }
                  Thread.sleep(15000);

                } catch (InterruptedException ex) {
                  publisherThread.currentThread().interrupt();
                } catch (MqttException ex) {
                  System.err.println("[MqttGateway] Error: " + ex.getMessage());
                }
              }
            });
    System.out.println("[MqttGateway] Publish started.");
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    if (publisherThread != null) {
      publisherThread.interrupt();
    }
    if (client != null) {
      try {
        client.disconnect();
      } catch (MqttException ignored) {
      }
    }
  }
}
