package com.boyan.influx;

import org.eclipse.paho.client.mqttv3.IMqttMessageListener;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.influxdb.client.InfluxDBClient;
import com.influxdb.client.WriteApiBlocking;
import com.influxdb.client.write.Point;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InfluxActivatorTests {

  @Mock private InfluxDBClient influxClient;
  @Mock private WriteApiBlocking writeApi;
  @Mock private MqttClient mqttClient;

  private InfluxActivator activator;
  private static final String MQTT_TOPIC = "building/temperature";
  private static final Double TEMPERATURE_VALUE = 23.5;

  @BeforeEach
  void setUp() {
    // Create an anonymous subclass to override the factory methods
    activator =
        new InfluxActivator(
            "http://localhost:8086", "tcp://localhost:1883", "myToken", "boyan", "telemetry") {
          @Override
          protected InfluxDBClient createInfluxDBClient() {
            return influxClient;
          }

          @Override
          protected MqttClient createMqttClient() {
            return mqttClient;
          }
        };
  }

  @Test
  void startShouldConnectAndSubscribe() throws Exception {
    when(influxClient.getWriteApiBlocking()).thenReturn(writeApi);

    activator.start(null);

    verify(influxClient).getWriteApiBlocking();
    verify(mqttClient).connect();
    verify(mqttClient).subscribe(eq(MQTT_TOPIC), any(IMqttMessageListener.class));
  }

  @Test
  void messageListenerShouldWritePointForValidPayload() throws Exception {
    when(influxClient.getWriteApiBlocking()).thenReturn(writeApi);
    activator.start(null);

    ArgumentCaptor<IMqttMessageListener> captor =
        ArgumentCaptor.forClass(IMqttMessageListener.class);
    verify(mqttClient).subscribe(eq(MQTT_TOPIC), captor.capture());
    IMqttMessageListener listener = captor.getValue();

    MqttMessage msg = new MqttMessage(TEMPERATURE_VALUE.toString().getBytes());
    listener.messageArrived(MQTT_TOPIC, msg);

    ArgumentCaptor<Point> pointCaptor = ArgumentCaptor.forClass(Point.class);
    verify(writeApi).writePoint(pointCaptor.capture());
    Point written = pointCaptor.getValue();
    assertThat(written).isNotNull();
    assertThat(written.toLineProtocol()).contains("temperature,source=mqtt");
    assertThat(written.getFields()).extracting("value").isEqualTo(TEMPERATURE_VALUE);
  }

  @Test
  void messageListenerShouldNotWriteForInvalidPayload() throws Exception {
    when(influxClient.getWriteApiBlocking()).thenReturn(writeApi);
    activator.start(null);

    ArgumentCaptor<IMqttMessageListener> captor =
        ArgumentCaptor.forClass(IMqttMessageListener.class);
    verify(mqttClient).subscribe(eq(MQTT_TOPIC), captor.capture());
    IMqttMessageListener listener = captor.getValue();

    // Invalid payload
    MqttMessage msg = new MqttMessage("not-a-number".getBytes());
    listener.messageArrived(MQTT_TOPIC, msg);

    verify(writeApi, never()).writePoint(any(Point.class));
  }

  @Test
  void stopShouldDisconnectAndClose() throws Exception {
    when(influxClient.getWriteApiBlocking()).thenReturn(writeApi);
    when(mqttClient.isConnected()).thenReturn(true);

    activator.start(null);
    activator.stop(null);

    verify(mqttClient).disconnect();
    verify(influxClient).close();
  }
}
