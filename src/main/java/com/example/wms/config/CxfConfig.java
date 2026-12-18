package com.example.wms.config;

import com.example.wms.ws.MaterialWebServiceImpl;
import org.apache.cxf.Bus;
import org.apache.cxf.jaxws.EndpointImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import jakarta.xml.ws.Endpoint;

@Configuration
public class CxfConfig {

    @Bean
    public Endpoint materialEndpoint(Bus bus, MaterialWebServiceImpl materialWebService) {
        EndpointImpl endpoint = new EndpointImpl(bus, materialWebService);
        endpoint.publish("/material");
        return endpoint;
    }
}
