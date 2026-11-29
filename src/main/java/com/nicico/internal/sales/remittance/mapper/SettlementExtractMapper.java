package com.nicico.internal.sales.remittance.mapper;

import com.nicico.internal.sales.remittance.dto.SettlementExtractDto;
import com.nicico.internal.sales.remittance.model.SettlementExtractModel;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface SettlementExtractMapper {

	SettlementExtractDto.Info toDTO(SettlementExtractModel model);

	SettlementExtractModel fromDTO(SettlementExtractDto.Create request);
}