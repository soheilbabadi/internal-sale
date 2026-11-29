package com.nicico.internal.sales.remittance.mapper;

import com.nicico.internal.sales.remittance.dto.RemittanceMasterDto;
import com.nicico.internal.sales.remittance.model.RemittanceMasterModel;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface RemittanceMasterMapper {
	RemittanceMasterDto.Info toDTO(RemittanceMasterModel model);

	RemittanceMasterModel fromDTO(RemittanceMasterDto.Create request);
}
