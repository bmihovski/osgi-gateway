package com.boyan.command;

import com.boyan.command.api.DeviceCommandService;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.json.JSONObject;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

public class MqttCommandActivator implements BundleActivator {
  private MqttClient mqttClient;

  @Override
  public void start(BundleContext context) throws Exception {
    mqttClient = new MqttClient("tcp://localhost:1883", "command-handler");
    mqttClient.connect();
    mqttClient.subscribe(
        "building/commands",
        (topic, message) -> {
          String payload = new String(message.getPayload());
          System.out.println("[CommandHandler] Received: " + payload);
          ServiceReference<DeviceCommandService> ref =
              context.getServiceReference(DeviceCommandService.class);
          if (ref != null) {
            DeviceCommandService cmd = context.getService(ref);
            try {
              JSONObject json = new JSONObject(payload);
              int reg = json.getInt("register");

            } catch (Exception e) {
              System.err.println("[CommandHandler] Error parsing JSON: " + e.getMessage());
            } finally {
              context.ungetService(ref);
            }
          } else {
            System.err.println("[CommandHandler] No DeviceCommandService found.");
          }
          System.out.println("[CommandHandler] MQTT command listener ready.");
        });
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    if (mqttClient != null) {
      try {
        mqttClient.disconnect();
      } catch (MqttException ignored) {
      }
    }
  }
}
