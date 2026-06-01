package com.boyan.modbus.server;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

import com.ghgande.j2mod.modbus.facade.ModbusTCPMaster;
import com.ghgande.j2mod.modbus.procimg.InputRegister;

/**
 * OSGi bundle activator that bridges Modbus TCP reads to MQTT, periodically publishing the
 * temperature register value to a topic.
 */
public class ModbusServerActivator implements BundleActivator {

  private ModbusTCPMaster master;
  private MqttClient mqttClient;
  private Thread readerThread;
  private final String modbusHost;
  private final int modbusPort;
  private final String mqttUrl;

  public ModbusServerActivator() {
    this("localhost", 1502, "tcp://localhost:1883");
  }

  public ModbusServerActivator(String modbusHost, int modbusPort, String mqttUrl) {
    this.modbusHost = modbusHost;
    this.modbusPort = modbusPort;
    this.mqttUrl = mqttUrl;
  }

  // factory methods (testable)
  protected ModbusTCPMaster createMaster() throws Exception {
    return new ModbusTCPMaster(modbusHost, modbusPort);
  }

  protected MqttClient createMqttClient() throws Exception {
    return new MqttClient(mqttUrl, "modbus-master");
  }

  @Override
  public void start(BundleContext context) throws Exception {
    master = createMaster();
    master.connect();

    mqttClient = createMqttClient();
    mqttClient.connect();

    readerThread =
        Thread.startVirtualThread(
            () -> {
              while (!Thread.currentThread().isInterrupted()) {
                try {
                  InputRegister[] regs = master.readMultipleRegisters(0, 1);
                  double temperature = regs[0].getValue() / 10.0;
                  System.out.printf("[Modbus->MQTT] Read temperature: %.1f°C%n", temperature);

                  MqttMessage msg = new MqttMessage(String.valueOf(temperature).getBytes());
                  msg.setQos(1);
                  mqttClient.publish("building/temperature", msg);

                  Thread.sleep(5000);
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                } catch (Exception e) {
                  System.err.println("[Modbus->MQTT] Error: " + e.getMessage());
                }
              }
            });

    System.out.println("Modbus->MQTT bridge started");
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    if (readerThread != null) readerThread.interrupt();
    if (master != null) master.disconnect();
    if (mqttClient != null && mqttClient.isConnected()) mqttClient.disconnect();
  }

  // helper for testing
  public double readTemperatureDirect() throws Exception {
    InputRegister[] regs = master.readMultipleRegisters(0, 1);
    return regs[0].getValue() / 10.0;
  }
}
