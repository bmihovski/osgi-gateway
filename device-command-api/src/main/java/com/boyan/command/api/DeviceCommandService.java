package com.boyan.command.api;

public interface DeviceCommandService {
  /**
   * Set a writtable Modbus register value.
   *
   * @param register Register address (0-based offset)
   * @param value Value in engineering units
   */
  void setRegister(int register, double value);
}
