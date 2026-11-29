package com.nicico.internal.sales.ime.offering.dto;

import com.nicico.internal.sales.goods.dto.GoodsMapper;
import com.nicico.internal.sales.ime.offering.model.ImeOfferingLetterItemModel;
import com.nicico.internal.sales.ime.offering.model.ImeOfferingLetterMasterModel;
import com.nicico.internal.sales.loading.dto.LoadingPlaceMapper;
import com.nicico.internal.sales.pricing.dto.QCAnalysisMapper;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", uses = {GoodsMapper.class, LoadingPlaceMapper.class, QCAnalysisMapper.class}, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface ImeOfferingLetterMapper {

	@Mapping(target = "goods", source = "goods")
	ImeOfferingLetterDto.MasterInfo toMasterInfo(ImeOfferingLetterMasterModel model);

	ImeOfferingLetterMasterModel toMasterModel(ImeOfferingLetterDto.MasterSaveRequest request);

	@Mapping(target = "loadingPlace", expression = "java(model.getLoadingPlace() != null ? toLoadingPlaceInfo(model.getLoadingPlace()) : (model.getQcAnalysisItem() != null && model.getQcAnalysisItem().getLoadingPlaceModel() != null ? toLoadingPlaceInfo(model.getQcAnalysisItem().getLoadingPlaceModel()) : null))")
	@Mapping(target = "qcAnalysisItem", source = "qcAnalysisItem")
	@Mapping(target = "barrelRange", expression = "java(model.getBarrelRange() != null ? model.getBarrelRange() : (model.getQcAnalysisItem() != null && model.getQcAnalysisItem().getFromBarrelNo() != null ? (model.getQcAnalysisItem().getToBarrelNo() != null ? model.getQcAnalysisItem().getFromBarrelNo() + \"-\" + model.getQcAnalysisItem().getToBarrelNo() : String.valueOf(model.getQcAnalysisItem().getFromBarrelNo())) : null))")
	@Mapping(target = "barrelCount", expression = "java(model.getBarrelCount() != null ? model.getBarrelCount() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getTotalBarrelsCount() : null))")
	@Mapping(target = "grossWetWeight", expression = "java(model.getGrossWetWeight() != null ? model.getGrossWetWeight() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getGrossWetWeight() : null))")
	@Mapping(target = "barrelWeight", expression = "java(model.getBarrelWeight() != null ? model.getBarrelWeight() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getBarrelWeight() : null))")
	@Mapping(target = "netDryWeight", expression = "java(model.getNetDryWeight() != null ? model.getNetDryWeight() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getNetDryWeight() : null))")
	@Mapping(target = "netWetWeight", expression = "java(model.getNetWetWeight() != null ? model.getNetWetWeight() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getNetWetWeight() : null))")
	@Mapping(target = "hasSulfur", expression = "java(model.getHasSulfur() != null ? model.getHasSulfur() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getHasSulfur() : null))")
	@Mapping(target = "withSelenium", expression = "java(model.getWithSelenium() != null ? model.getWithSelenium() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getWithSelenium() : null))")
	@Mapping(target = "isSellable", expression = "java(model.getIsSellable() != null ? model.getIsSellable() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getIsSellable() : null))")
	@Mapping(target = "moisturePct", expression = "java(model.getMoisturePct() != null ? model.getMoisturePct() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getMoisturePct() : null))")
	@Mapping(target = "auPct", expression = "java(model.getAuPct() != null ? model.getAuPct() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getAuPct() : null))")
	@Mapping(target = "auKg", expression = "java(model.getAuKg() != null ? model.getAuKg() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getAuKg() : null))")
	@Mapping(target = "agPct", expression = "java(model.getAgPct() != null ? model.getAgPct() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getAgPct() : null))")
	@Mapping(target = "agKg", expression = "java(model.getAgKg() != null ? model.getAgKg() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getAgKg() : null))")
	@Mapping(target = "sePct", expression = "java(model.getSePct() != null ? model.getSePct() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getSePct() : null))")
	@Mapping(target = "seKg", expression = "java(model.getSeKg() != null ? model.getSeKg() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getSeKg() : null))")
	@Mapping(target = "cuPct", expression = "java(model.getCuPct() != null ? model.getCuPct() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getCuPct() : null))")
	@Mapping(target = "moPct", expression = "java(model.getMoPct() != null ? model.getMoPct() : (model.getQcAnalysisItem() != null ? model.getQcAnalysisItem().getMoPct() : null))")
	ImeOfferingLetterDto.ItemInfo toItemInfo(ImeOfferingLetterItemModel model);

	ImeOfferingLetterItemModel toItemModel(ImeOfferingLetterDto.ItemSaveRequest request);

	default com.nicico.internal.sales.loading.dto.LoadingPlaceDto.Info toLoadingPlaceInfo(com.nicico.internal.sales.loading.model.LoadingPlaceModel model) {
		if (model == null) return null;
		com.nicico.internal.sales.loading.dto.LoadingPlaceDto.Info info = new com.nicico.internal.sales.loading.dto.LoadingPlaceDto.Info();
		info.setId(model.getId());
		info.setPlaceTitle(model.getPlaceTitle());
		info.setPlaceValue(model.getPlaceValue());
		return info;
	}
}
