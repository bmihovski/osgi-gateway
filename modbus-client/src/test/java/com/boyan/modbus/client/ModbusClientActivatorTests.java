package com.boyan.modbus.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import com.boyan.temperature.api.TemperatureService;
import com.ghgande.j2mod.modbus.procimg.SimpleProcessImage;
import com.ghgande.j2mod.modbus.slave.ModbusSlave;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ModbusClientActivatorTests {

  @Mock BundleContext context;
  @Mock ServiceReference<TemperatureService> serviceRef;
  @Mock TemperatureService tempService;
  @Mock ModbusSlave slave;

  private ModbusClientActivator client;
  private SimpleProcessImage capturedImage;

  @BeforeEach
  void setUp() throws Exception {
    client =
        new ModbusClientActivator(0) {
          @Override
          protected ModbusSlave createSlave(int port, SimpleProcessImage image) {
            capturedImage = image;
            return slave;
          }
        };
  }

  @Test
  void startShouldOpenSlaveAndStartUpdater() throws Exception {
    when(context.getServiceReference(TemperatureService.class)).thenReturn(serviceRef);
    when(context.getService(serviceRef)).thenReturn(tempService);
    when(tempService.getTemperature()).thenReturn(23.5);

    client.start(context);

    verify(slave).open();
    // Let the updater run a couple of cycles
    Thread.sleep(100);
    verify(tempService, atLeastOnce()).getTemperature();
    assertThat(capturedImage.getRegister(0).getValue()).isEqualTo(235);
  }

  @Test
  void updaterShouldIgnoreNaN() throws Exception {
    when(context.getServiceReference(TemperatureService.class)).thenReturn(serviceRef);
    when(context.getService(serviceRef)).thenReturn(tempService);
    when(tempService.getTemperature()).thenReturn(Double.NaN);

    client.start(context);

    Thread.sleep(100);
    // Register should stay at initial value 255 (not overwritten to 0)
    assertThat(capturedImage.getRegister(0).getValue()).isEqualTo(255);
  }
}
