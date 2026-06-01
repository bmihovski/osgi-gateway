package com.boyan.modbus.client;

import java.net.ServerSocket;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import com.boyan.temperature.api.TemperatureService;
import com.ghgande.j2mod.modbus.facade.ModbusTCPMaster;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModbusClientActivatorIT {

  @Mock BundleContext context;
  @Mock ServiceReference<TemperatureService> serviceRef;
  @Mock TemperatureService tempService;

  private ModbusClientActivator client;
  private int port;

  @BeforeEach
  void setUp() throws Exception {
    port = findFreePort();
    client = new ModbusClientActivator(port);

    // Configure the mock OSGi to return our dummy service
    when(context.getServiceReference(TemperatureService.class)).thenReturn(serviceRef);
    when(context.getService(serviceRef)).thenReturn(tempService);
  }

  @AfterEach
  void tearDown() throws Exception {
    if (client != null) {
      client.stop(context);
    }
  }

  private int findFreePort() throws Exception {
    try (ServerSocket s = new ServerSocket(0)) {
      return s.getLocalPort();
    }
  }

  @Test
  void shouldUpdateRegisterFromTemperatureService() throws Exception {
    when(tempService.getTemperature()).thenReturn(27.3);

    client.start(context);

    org.awaitility.Awaitility.await()
        .atMost(20, java.util.concurrent.TimeUnit.SECONDS)
        .untilAsserted(
            () -> {
              ModbusTCPMaster master = new ModbusTCPMaster("127.0.0.1", port);
              master.connect();
              int raw = master.readMultipleRegisters(0, 1)[0].getValue();
              master.disconnect();
              assertThat(raw).isEqualTo(273);
            });
  }
}
