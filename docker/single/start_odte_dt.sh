#!/bin/bash

docker run --name=odte-dt \
    -p 6666:5555 \
    -p 7777:3000 \
    -p 1234:1234 \
    -v $(pwd)/dt_conf.yaml:/usr/local/src/mvnapp/dt_conf.yaml \
    -v $(pwd)/logback.xml:/usr/local/src/mvnapp/src/main/resources/logback.xml \
    -v $(pwd)/logback.xml:/usr/local/src/mvnapp/target/classes/logback.xml \
    -d registry.gitlab.com/dt-trustworthiness/digital-twin-iiot-device:0.1