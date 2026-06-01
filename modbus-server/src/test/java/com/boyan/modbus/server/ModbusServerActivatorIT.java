package com.boyan.modbus.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;

import com.boyan.modbus.client.ModbusClientActivator;
import com.boyan.temperature.api.TemperatureService;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.concurrent.CopyOnWriteArrayList;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@ExtendWith(MockitoExtension.class)
class ModbusServerActivatorIT {
  private static final int MQTT_PORT = 1883;

  @Container
  static GenericContainer<?> mqttBroker =
      new GenericContainer<>("eclipse-mosquitto:2.0.15")
          .withExposedPorts(MQTT_PORT)
          .withCopyToContainer(
              Transferable.of("allow_anonymous true\nlistener " + MQTT_PORT),
              "/mosquitto/config/mosquitto.conf")
          .waitingFor(Wait.forLogMessage(".*mosquitto version.*", 1));

  @Mock BundleContext slaveContext;
  @Mock ServiceReference<TemperatureService> tempRef; // not used, but mock context requires it

  private ModbusClientActivator slave;
  private ModbusServerActivator master;
  private MqttClient subscriber;
  private CopyOnWriteArrayList<String> receivedMessages;
  private int modbusPort;
  private String mqttUrl;

  @BeforeEach
  void setUp() throws Exception {
    modbusPort = findFreePort();
    mqttUrl = "tcp://" + mqttBroker.getHost() + ":" + mqttBroker.getMappedPort(MQTT_PORT);

    // 1. Start an in-process Modbus slave with fixed registers [255, 0]
    slave = new ModbusClientActivator(modbusPort);
    when(slaveContext.getServiceReference(TemperatureService.class)).thenReturn(null);
    slave.start(slaveContext);

    // 2. Create a subscriber to listen for MQTT messages from the master
    subscriber = new MqttClient(mqttUrl, "test-verifier");
    subscriber.connect();
    receivedMessages = new CopyOnWriteArrayList<>();
    subscriber.subscribe(
        "building/temperature",
        (topic, msg) -> {
          receivedMessages.add(new String(msg.getPayload()));
        });

    // 3. Start the master – it connects to the in-process slave and the MQTT broker
    master = new ModbusServerActivator("127.0.0.1", modbusPort, mqttUrl);
    master.start(null); // BundleContext not needed
  }

  @AfterEach
  void tearDown() throws Exception {
    if (subscriber != null && subscriber.isConnected()) {
      subscriber.disconnect();
    }
    if (master != null) {
      master.stop(null);
    }
    if (slave != null) {
      slave.stop(slaveContext);
    }
  }

  private int findFreePort() throws Exception {
    try (ServerSocket s = new ServerSocket(0)) {
      return s.getLocalPort();
    }
  }

  @Test
  void shouldReadSlaveRegisterAndPublishToMqtt() {
    await().atMost(Duration.ofSeconds(10)).until(() -> !receivedMessages.isEmpty());

    double receivedValue = Double.parseDouble(receivedMessages.get(0));
    assertThat(receivedValue).isGreaterThan(18.0);
  }
}
