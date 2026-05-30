package com.boyan.consumer;

import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import com.boyan.temperature.api.TemperatureService;

public class TemperatureConsumerActivator implements BundleActivator {

  @Override
  public void start(BundleContext context) throws Exception {
     ServiceReference<TemperatureService> ref = context.getServiceReference(TemperatureService.class);
    if (ref != null) {
      TemperatureService service = context.getService(ref);
      System.out.println("TemperatureConsumer Temperature: " + String.format("%.2f", service.getTemperature()));
    } else {
      System.out.println("TemperatureConsumer No Temperature service is available!");
    }
    
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    System.out.println("TemperatureConsumer Bundle stopped ");
  }
}
