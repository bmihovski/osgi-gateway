package com.boyan.modbus.client;

import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import com.boyan.temperature.api.TemperatureService;
import com.ghgande.j2mod.modbus.procimg.SimpleProcessImage;
import com.ghgande.j2mod.modbus.procimg.SimpleRegister;
import com.ghgande.j2mod.modbus.slave.ModbusSlave;
import com.ghgande.j2mod.modbus.slave.ModbusSlaveFactory;

/**
 * OSGi bundle activator that starts a Modbus TCP slave simulator and updates its first register
 * with the latest temperature value.
 */
public class ModbusClientActivator implements BundleActivator {

  private ModbusSlave slave;
  private Thread updaterThread;
  private final int port;

  public ModbusClientActivator() {
    this.port = 1502;
  }

  public ModbusClientActivator(int port) {
    this.port = port;
  }

  // --- factory methods (overridable in tests) ---
  protected SimpleProcessImage createProcessImage() {
    SimpleProcessImage image = new SimpleProcessImage();
    image.addRegister(new SimpleRegister(255)); // initial dummy
    image.addRegister(new SimpleRegister(0));
    return image;
  }

  protected ModbusSlave createSlave(int port, SimpleProcessImage image) throws Exception {
    ModbusSlave s = ModbusSlaveFactory.createTCPSlave(port, 5);
    s.addProcessImage(1, image);
    return s;
  }

  protected double getTemperatureFromContext(BundleContext context) {
    ServiceReference<TemperatureService> ref =
        context.getServiceReference(TemperatureService.class);
    if (ref != null) {
      TemperatureService service = context.getService(ref);
      double temp = service.getTemperature();
      context.ungetService(ref);
      return temp;
    }
    // Fallback: random value
    return 18.0 + (Math.random() * 12.0);
  }

  @Override
  public void start(BundleContext context) throws Exception {
    SimpleProcessImage image = createProcessImage();
    slave = createSlave(port, image);
    slave.open();
    System.out.println("Modbus slave simulator started on port " + port);

    updaterThread =
        Thread.startVirtualThread(
            () -> {
              while (!Thread.currentThread().isInterrupted()) {
                try {
                  double newTemp = getTemperatureFromContext(context);
                  if (!Double.isNaN(newTemp)) {
                    int raw = (int) Math.round(newTemp * 10);
                    image.setRegister(0, new SimpleRegister(raw));
                    System.out.printf("[Slave] Register updated: %.2f°C (raw=%d)%n", newTemp, raw);
                  }
                  Thread.sleep(15000);
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                } catch (Exception e) {
                  System.err.println("[Slave] Error: " + e.getMessage());
                }
              }
            });
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    if (updaterThread != null) {
      updaterThread.interrupt();
    }
    if (slave != null) {
      slave.close();
    }
    System.out.println("Modbus slave simulator stopped");
  }
}
