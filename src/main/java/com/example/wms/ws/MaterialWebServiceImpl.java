package com.example.wms.ws;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.wms.entity.Material;
import com.example.wms.mapper.doc.MaterialMapper;
import jakarta.jws.WebService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@WebService(serviceName = "MaterialWebService", targetNamespace = "http://wms.example.com/ws",
        endpointInterface = "com.example.wms.ws.MaterialWebService")
public class MaterialWebServiceImpl implements MaterialWebService {

    private final MaterialMapper materialMapper;

    @Override
    public String syncMaterial(String code, String name, String spec, String unit) {
        if (code == null || code.isBlank() || name == null || name.isBlank()) {
            return "ERROR:code/name required";
        }
        Material existing = materialMapper.selectOne(
                new LambdaQueryWrapper<Material>().eq(Material::getCode, code));
        if (existing == null) {
            Material material = new Material();
            material.setCode(code);
            material.setName(name);
            material.setSpec(spec);
            material.setUnit(unit == null || unit.isBlank() ? "个" : unit);
            material.setSafetyStock(0);
            material.setStatus(1);
            materialMapper.insert(material);
        } else {
            existing.setName(name);
            existing.setSpec(spec);
            if (unit != null && !unit.isBlank()) {
                existing.setUnit(unit);
            }
            materialMapper.updateById(existing);
        }
        return "OK:" + code;
    }

    @Override
    public String listMaterials() {
        List<Material> materials = materialMapper.selectList(null);
        if (materials.isEmpty()) {
            return "EMPTY";
        }
        StringBuilder sb = new StringBuilder();
        for (Material material : materials) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(material.getCode()).append('|')
                    .append(material.getName()).append('|')
                    .append(material.getSpec() == null ? "" : material.getSpec()).append('|')
                    .append(material.getUnit() == null ? "" : material.getUnit());
        }
        return sb.toString();
    }
}
