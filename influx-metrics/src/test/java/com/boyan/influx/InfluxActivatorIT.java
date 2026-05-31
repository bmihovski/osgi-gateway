package com.boyan.influx;

import java.time.Duration;

import org.awaitility.Awaitility;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.InfluxDBContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.InfluxDBClientFactory;
import com.influxdb.client.QueryApi;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class InfluxActivatorIT {
  private static final String MQTT_BROKER_IMAGE = "eclipse-mosquitto";
  private static final String INFLUXDB_IMAGE = "influxdb:2";
  private static final String MQTT_TOPIC = "building/temperature";
  private static final String INFLUXDB_BUCKET = "telemetry";
  private static final String INFLUXDB_ORG = "boyan";
  private static final String INFLUXDB_TOKEN = "myToken";
  private static final String INFLUXDB_MEASUREMENT = "temperature";
  private static final String MQTT_CLIENT_ID = "test-client";
  private static final Double MQTT_MESSAGE = 23.4;
  private static final int MQTT_PORT = 1883;
  private static final int INFLUXDB_PORT = 8086;

  @Container
  static GenericContainer<?> mqttBroker =
      new GenericContainer<>(MQTT_BROKER_IMAGE)
          .withExposedPorts(1883)
          .withCopyToContainer(
              Transferable.of("allow_anonymous true\nlistener " + MQTT_PORT),
              "/mosquitto/config/mosquitto.conf")
          .waitingFor(Wait.forLogMessage(".*mosquitto version.*", 1));

  @Container
  static InfluxDBContainer<?> influxDb =
      new InfluxDBContainer<>(DockerImageName.parse(INFLUXDB_IMAGE))
          .withAdminToken(INFLUXDB_TOKEN)
          .withOrganization(INFLUXDB_ORG)
          .withBucket(INFLUXDB_BUCKET)
          .withExposedPorts(INFLUXDB_PORT);

  private InfluxActivator activator;
  private static String mqttUrl;
  private static String influxUrl;

  @BeforeEach
  void setUp() throws Exception {
    influxUrl = "http://" + influxDb.getHost() + ":" + influxDb.getFirstMappedPort();
    mqttUrl = "tcp://" + mqttBroker.getHost() + ":" + mqttBroker.getFirstMappedPort();

    activator =
        new InfluxActivator(influxUrl, mqttUrl, INFLUXDB_TOKEN, INFLUXDB_ORG, INFLUXDB_BUCKET);
    // Start the activator - null is the bundle context, which is not used in this test
    activator.start(null);
  }

  @AfterEach
  void tearDownActivator() throws Exception {
    if (activator != null) {
      activator.stop(null);
    }
  }

  @AfterAll
  static void tearDownContainers() {
    influxDb.stop();
    mqttBroker.stop();
  }

  @Test
  void testEndToEnd_TemperatureMessageViaMQTT_WrittenToInfluxDB() throws Exception {
    // Publish a temperature message using a separate MQTT client
    MqttClient testClient = new MqttClient(mqttUrl, MQTT_CLIENT_ID);

    testClient.connect();
    MqttMessage testMessage = new MqttMessage(MQTT_MESSAGE.toString().getBytes());
    testClient.publish(MQTT_TOPIC, testMessage);
    testClient.disconnect();

    // Wait for the activator to write the point into InfluxDB
    Awaitility.await()
        .atMost(Duration.ofSeconds(10))
        .pollInterval(Duration.ofMillis(200))
        .untilAsserted(
            () -> {
              InfluxDBClient queryClient =
                  InfluxDBClientFactory.create(
                      influxUrl, INFLUXDB_TOKEN.toCharArray(), INFLUXDB_ORG, INFLUXDB_BUCKET);

              QueryApi queryApi = queryClient.getQueryApi();
              var result =
                  queryApi.query(
                      String.format(
                          "from(bucket:\"%s\") |> range(start: -1m) |> filter(fn: (r) =>"
                              + " r._measurement == \"%s\")",
                          INFLUXDB_BUCKET, INFLUXDB_MEASUREMENT));

              assertThat(result).isNotNull();
              assertThat(result.getFirst().getRecords())
                  .extracting("value")
                  .containsExactly(MQTT_MESSAGE);
              queryClient.close();
            });
  }
}
