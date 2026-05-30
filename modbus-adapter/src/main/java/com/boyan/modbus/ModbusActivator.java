package com.boyan.modbus;

import com.boyan.command.api.DeviceCommandService;
import com.boyan.temperature.api.TemperatureService;
import com.ghgande.j2mod.modbus.facade.ModbusTCPMaster;
import com.ghgande.j2mod.modbus.procimg.SimpleProcessImage;
import com.ghgande.j2mod.modbus.procimg.SimpleRegister;
import com.ghgande.j2mod.modbus.slave.ModbusSlave;
import com.ghgande.j2mod.modbus.slave.ModbusSlaveFactory;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;

public class ModbusActivator implements BundleActivator {
  private ModbusSlave slave;
  private ModbusTCPMaster master;
  private Thread pollingThread;
  private ServiceRegistration<TemperatureService> tempReg;
  private ServiceRegistration<DeviceCommandService> cmdReg;

  @Override
  public void start(BundleContext context) throws Exception {

    SimpleProcessImage image = new SimpleProcessImage();
    image.addRegister(new SimpleRegister(255));
    image.addRegister(new SimpleRegister(210));
    // Create a TCP slave with 5 listener threads
    slave = ModbusSlaveFactory.createTCPSlave(1502, 5);
    // Add procesor image for unit UId 1
    slave.addProcessImage(1, image);
    slave.open();
    System.out.println("ModbusAdapter Mock Modbus slave started on port 1502.");
    // Create Modbus master client that read from our own slave
    master = new ModbusTCPMaster("127.0.0.1", 1502);
    master.connect();

    // Temp service read reg 0
    TemperatureService tempService =
        () -> {
          try {
            return master.readMultipleRegisters(0, 1)[0].getValue() / 10.0;
          } catch (Exception e) {
            return Double.NaN;
          }
        };
    tempReg = context.registerService(TemperatureService.class, tempService, null);
    // DeviceCommandService write to any register via master
    DeviceCommandService cmdService =
        (register, value) -> {
          try {
            int raw = (int) Math.round(value * 10);
            master.writeSingleRegister(register, new SimpleRegister(raw));
            System.out.println(
                "[ModbusAdapter] Register " + register + " set to " + raw + " [raw]");
          } catch (Exception e) {
            System.err.println("[ModbusAdapter] Write failed: " + e.getMessage());
          }
        };
    cmdReg = context.registerService(DeviceCommandService.class, cmdService, null);

    pollingThread =
        Thread.startVirtualThread(
            () -> {
              while (!Thread.currentThread().isInterrupted()) {
                try {
                  // Simulate temperature fluctuation
                  double newTemp = 20.0 + (Math.random() * 8.0);
                  int regValue = (int) (newTemp * 10);
                  image.setRegister(0, new SimpleRegister(regValue));
                  System.out.println("[ModbusAdapter] Temperature updated: " + String.format("%.2f", newTemp) + "°C");
                  Thread.sleep(15000);
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                }
              }
            });
    // Virtual thread is already started by startVirtualThread()
    System.out.println("ModbusAdapter started.");
  }

  @Override
  public void stop(BundleContext context) throws Exception {
		if (tempReg != null) {
			tempReg.unregister();
		}
		if (cmdReg != null) {
			cmdReg.unregister();
		}
		if (pollingThread != null) {
			pollingThread.interrupt();
		}
		if (master != null) {
			master.disconnect();
		}
		if (slave != null) {
			slave.close();
		}
	}
}
