
# OSGi Gateway

An OSGi-based gateway that generates dummy temperature data, exposes it through Modbus, publishes it to MQTT, and persists it in InfluxDB. It also provides a simple REST endpoint to fetch the latest temperature.

## Architecture Overview

1. **Modbus Server** generates dummy temperature values and exposes them via Modbus registers.
2. **Modbus Client** reads Modbus registers and publishes temperature data to MQTT.
3. **Influx Metrics** subscribes to MQTT and writes temperature data to InfluxDB.
4. **REST API** exposes the latest MQTT temperature value via HTTP.

## Prerequisites

- Local **Mosquitto** MQTT broker
- **Apache Karaf**
- **Docker** (for InfluxDB)

## InfluxDB (Docker)

Start InfluxDB with the following command:

```
docker run -d --name influxdb \
  -p 8086:8086 \
  -e DOCKER_INFLUXDB_INIT_MODE=setup \
  -e DOCKER_INFLUXDB_INIT_USERNAME=admin \
  -e DOCKER_INFLUXDB_INIT_PASSWORD=admin12345 \
  -e DOCKER_INFLUXDB_INIT_ORG=boyan \
  -e DOCKER_INFLUXDB_INIT_BUCKET=telemetry \
  -e DOCKER_INFLUXDB_INIT_ADMIN_TOKEN=myToken \
  influxdb:2
```

## Build

From the project root:

```
mvn clean install
```

## Run in Karaf

Start Karaf and install the feature repository and the gateway feature:

```
feature:repo-add mvn:com.boyan/gateway-features/1.0.0/xml/features
feature:install gateway-all
```

## MQTT Topics

- `building/temperature` — temperature updates published by the Modbus client.

## REST API

- `GET /metrics` — returns the latest temperature in JSON format.

Example response:

```
{"temperature": 23.5}
```

## Notes

- Default MQTT broker: `tcp://localhost:1883`
- Default InfluxDB URL: `http://localhost:8086`
- Default bucket: `telemetry`
- Default org: `boyan`
- Default token: `myToken`
