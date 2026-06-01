package com.boyan.rest;

import java.io.ByteArrayOutputStream;

import org.eclipse.paho.client.mqttv3.IMqttMessageListener;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.osgi.framework.BundleContext;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RestActivatorTests {

  @Mock BundleContext context;
  @Mock MqttClient mqttClient;
  @Mock HttpServer httpServer;

  private RestActivator activator;

  @BeforeEach
  void setUp() throws Exception {
    activator =
        new RestActivator(0, "tcp://localhost:1883") {
          @Override
          protected MqttClient createMqttClient(String url) {
            return mqttClient;
          }

          @Override
          protected HttpServer createHttpServer(int port) throws Exception {
            return httpServer;
          }
        };
  }

  @Test
  void startShouldConnectAndSubscribe() throws Exception {
    activator.start(context);

    verify(mqttClient).connect();
    verify(mqttClient).subscribe(eq("building/temperature"), any(IMqttMessageListener.class));
    verify(httpServer).createContext(eq("/metrics"), any(HttpHandler.class));
    verify(httpServer).start();
  }

  @Test
  void mqttMessageShouldUpdateLatestTemperature() throws Exception {
    ArgumentCaptor<IMqttMessageListener> listenerCaptor =
        ArgumentCaptor.forClass(IMqttMessageListener.class);
    doNothing().when(mqttClient).subscribe(eq("building/temperature"), listenerCaptor.capture());

    activator.start(context);

    IMqttMessageListener listener = listenerCaptor.getValue();
    MqttMessage msg = new MqttMessage("23.5".getBytes());
    listener.messageArrived("building/temperature", msg);

    ArgumentCaptor<HttpHandler> handlerCaptor = ArgumentCaptor.forClass(HttpHandler.class);
    verify(httpServer).createContext(eq("/metrics"), handlerCaptor.capture());
    HttpHandler handler = handlerCaptor.getValue();

    HttpExchange exchange = mock(HttpExchange.class);
    Headers headers = new Headers();
    when(exchange.getResponseHeaders()).thenReturn(headers);

    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
    when(exchange.getResponseBody()).thenReturn(outputStream);

    handler.handle(exchange);

    String response = outputStream.toString();
    assertThat(response).isEqualTo("{\"temperature\": 23.5}");
    verify(exchange).sendResponseHeaders(200, 21);
  }

  @Test
  void endpointShouldReturnUnknownWhenNoMessageReceived() throws Exception {
    activator.start(context);

    ArgumentCaptor<HttpHandler> handlerCaptor = ArgumentCaptor.forClass(HttpHandler.class);
    verify(httpServer).createContext(eq("/metrics"), handlerCaptor.capture());
    HttpHandler handler = handlerCaptor.getValue();

    HttpExchange exchange = mock(HttpExchange.class);
    Headers headers = new Headers();
    when(exchange.getResponseHeaders()).thenReturn(headers);
    ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
    when(exchange.getResponseBody()).thenReturn(outputStream);

    handler.handle(exchange);

    String response = outputStream.toString();
    assertThat(response).isEqualTo("{\"temperature\": unknown}");
  }
}
