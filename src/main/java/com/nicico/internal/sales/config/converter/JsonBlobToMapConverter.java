package com.nicico.internal.sales.config.converter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

@Slf4j
@Converter
public class JsonBlobToMapConverter implements AttributeConverter<Map<String, Object>, byte[]> {

	private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

	@Override
	public byte[] convertToDatabaseColumn(Map<String, Object> attribute) {
		if (attribute == null || attribute.isEmpty()) {
			return null;
		}
		try {
			String json = OBJECT_MAPPER.writeValueAsString(attribute);
			return json.getBytes(StandardCharsets.UTF_8);
		} catch (Exception e) {
			log.error("خطا در تبدیل Map به BLOB برای متادیتای محاسبات: {}", e.getMessage());
			return null;
		}
	}

	@Override
	public Map<String, Object> convertToEntityAttribute(byte[] dbData) {
		if (dbData == null || dbData.length == 0) {
			return Collections.emptyMap();
		}
		try {
			String json = new String(dbData, StandardCharsets.UTF_8);
			return OBJECT_MAPPER.readValue(json, new TypeReference<Map<String, Object>>() {
			});
		} catch (Exception e) {
			log.error("خطا در تبدیل BLOB به Map: {}", e.getMessage());
			return Collections.emptyMap();
		}
	}
}
