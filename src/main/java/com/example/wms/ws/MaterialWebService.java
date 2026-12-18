package com.example.wms.ws;

import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebService;

@WebService(targetNamespace = "http://wms.example.com/ws")
public interface MaterialWebService {

    @WebMethod
    String syncMaterial(@WebParam(name = "code") String code,
                        @WebParam(name = "name") String name,
                        @WebParam(name = "spec") String spec,
                        @WebParam(name = "unit") String unit);

    @WebMethod
    String listMaterials();
}
