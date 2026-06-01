package com.boyan.rest;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Testcontainers
class RestActivatorIT {

  @Container
  static GenericContainer<?> mqttBroker =
      new GenericContainer<>("eclipse-mosquitto:2.0.15")
          .withExposedPorts(1883)
          .withCopyToContainer(
              Transferable.of("allow_anonymous true\nlistener 1883\n"),
              "/mosquitto/config/mosquitto.conf")
          .waitingFor(Wait.forLogMessage(".*mosquitto version.*", 1));

  private RestActivator activator;
  private int httpPort;
  private String mqttUrl;
  private MqttClient publisher;

  @BeforeEach
  void setUp() throws Exception {
    mqttUrl = "tcp://" + mqttBroker.getHost() + ":" + mqttBroker.getMappedPort(1883);
    httpPort = findFreePort();

    activator = new RestActivator(httpPort, mqttUrl);
    activator.start(null); // BundleContext not used

    publisher = new MqttClient(mqttUrl, "test-publisher");
    publisher.connect();
  }

  @AfterEach
  void tearDown() throws Exception {
    if (publisher != null && publisher.isConnected()) publisher.disconnect();
    if (activator != null) activator.stop(null);
  }

  private int findFreePort() throws IOException {
    try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }

  @Test
  void shouldReturnLatestTemperatureAfterMqttMessage() throws Exception {
    MqttMessage msg = new MqttMessage("27.8".getBytes());
    publisher.publish("building/temperature", msg);

    await()
        .atMost(Duration.ofSeconds(5))
        .until(() -> fetchTemperature().equals("{\"temperature\": 27.8}"));

    msg = new MqttMessage("19.2".getBytes());
    publisher.publish("building/temperature", msg);

    await()
        .atMost(Duration.ofSeconds(5))
        .until(() -> fetchTemperature().equals("{\"temperature\": 19.2}"));
  }

  @Test
  void shouldReturnUnknownBeforeAnyMessage() throws Exception {
    // Without publishing anything, the default is "unknown"
    String response = fetchTemperature();
    assertThat(response).isEqualTo("{\"temperature\": unknown}");
  }

  private String fetchTemperature() throws URISyntaxException, IOException, InterruptedException {
    HttpClient client = HttpClient.newHttpClient();
    HttpRequest request =
        HttpRequest.newBuilder()
            .uri(new URI("http://localhost:" + httpPort + "/metrics"))
            .GET()
            .build();
    HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
    return response.body();
  }
}
