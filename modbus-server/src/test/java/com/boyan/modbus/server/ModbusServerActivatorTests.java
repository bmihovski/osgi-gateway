package com.boyan.modbus.server;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.osgi.framework.BundleContext;

import com.ghgande.j2mod.modbus.facade.ModbusTCPMaster;
import com.ghgande.j2mod.modbus.procimg.Register;
import com.ghgande.j2mod.modbus.procimg.SimpleRegister;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModbusServerActivatorTests {

  @Mock BundleContext context;
  @Mock ModbusTCPMaster master;
  @Mock MqttClient mqttClient;

  private ModbusServerActivator activator;

  @BeforeEach
  void setUp() {
    activator =
        new ModbusServerActivator("localhost", 502, "tcp://localhost:1883") {
          @Override
          protected ModbusTCPMaster createMaster() {
            return master;
          }

          @Override
          protected MqttClient createMqttClient() {
            return mqttClient;
          }
        };
  }

  @Test
  void startShouldConnectBothClientsAndStartReader() throws Exception {
    Register[] regs = {new SimpleRegister(235)};
    when(master.readMultipleRegisters(0, 1)).thenReturn(regs);

    activator.start(context);

    verify(master).connect();
    verify(mqttClient).connect();

    // Let the reader thread run at least once
    Thread.sleep(100);
    verify(master, atLeastOnce()).readMultipleRegisters(0, 1);
    verify(mqttClient, atLeastOnce()).publish(eq("building/temperature"), any(MqttMessage.class));
  }

  @Test
  void readerShouldPublishCorrectTemperatureValue() throws Exception {
    Register[] regs = {new SimpleRegister(255)};
    when(master.readMultipleRegisters(0, 1)).thenReturn(regs);

    activator.start(context);

    ArgumentCaptor<MqttMessage> captor = ArgumentCaptor.forClass(MqttMessage.class);
    Thread.sleep(100);
    verify(mqttClient, atLeastOnce()).publish(eq("building/temperature"), captor.capture());

    String payload = new String(captor.getValue().getPayload());
    assertThat(payload).isEqualTo("25.5");
  }

  @Test
  void stopShouldDisconnectBothClients() throws Exception {
    when(master.readMultipleRegisters(0, 1)).thenReturn(new Register[] {new SimpleRegister(0)});
    when(mqttClient.isConnected()).thenReturn(true);

    activator.start(context);
    activator.stop(context);

    verify(master).disconnect();
    verify(mqttClient).disconnect();
  }

  @Test
  void readTemperatureDirectShouldReturnCorrectValue() throws Exception {
    Register[] regs = {new SimpleRegister(123)};
    when(master.readMultipleRegisters(0, 1)).thenReturn(regs);

    activator.start(context);
    assertThat(activator.readTemperatureDirect()).isEqualTo(12.3);
  }
}
