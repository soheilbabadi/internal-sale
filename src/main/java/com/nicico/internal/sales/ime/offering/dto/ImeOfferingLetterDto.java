package com.nicico.internal.sales.ime.offering.dto;

import com.nicico.internal.sales.goods.dto.GoodsDTO;
import com.nicico.internal.sales.loading.dto.LoadingPlaceDto;
import com.nicico.internal.sales.pricing.dto.QCAnalysisItemDto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

public class ImeOfferingLetterDto {

	@Data
	@Accessors(chain = true)
	@Schema(description = "اطلاعات مستر نامه عرضه")
	public static class MasterInfo implements Serializable {
		@Serial
		private static final long serialVersionUID = 1L;

		private Long id;
		private String indicatorNo;
		private Long goodsId;
		private GoodsDTO.Info goods;
		private Date offerDate;
		private String persianOfferDate;
		private String status;
		private String description;
		private String comment;
		private Date createdDate;
		private Date lastModifiedDate;
	}

	@Data
	@Accessors(chain = true)
	@Schema(description = "درخواست ایجاد یا ویرایش مستر عرضه")
	public static class MasterSaveRequest implements Serializable {
		@Serial
		private static final long serialVersionUID = 1L;

		private String indicatorNo;
		private Long goodsId;
		private Date offerDate;
		private String persianOfferDate;
		private String description;
	}

	@Data
	@Accessors(chain = true)
	@Schema(description = "اطلاعات ردیف عرضه")
	public static class ItemInfo implements Serializable {
		@Serial
		private static final long serialVersionUID = 1L;

		private Long id;
		private Long offeringMasterId;
		private Long qcAnalysisItemId;
		private QCAnalysisItemDto qcAnalysisItem;
		private LoadingPlaceDto.Info loadingPlace;

		private Integer rowNo;
		private String barrelRange;
		private Integer barrelCount;
		private BigDecimal grossWetWeight;
		private BigDecimal barrelWeight;
		private BigDecimal netWetWeight;
		private Boolean hasSulfur;
		private Boolean withSelenium;
		private Boolean isSellable;
		private BigDecimal netDryWeight;
		private BigDecimal offeringTonnageMt;
		private BigDecimal unitPriceRial;
		private BigDecimal barrelPricePerKg;
		private BigDecimal finalPricePerKg;

		private BigDecimal moisturePct;
		private BigDecimal auPct;
		private BigDecimal auKg;
		private BigDecimal agPct;
		private BigDecimal agKg;
		private BigDecimal sePct;
		private BigDecimal seKg;
		private BigDecimal cuPct;
		private BigDecimal moPct;

		@Schema(description = "متادیتای محاسبات و فرمول‌ها به صورت Map")
		private java.util.Map<String, Object> calculationMetadata;
	}

	@Data
	@Accessors(chain = true)
	@Schema(description = "درخواست ثبت یا ویرایش ردیف عرضه")
	public static class ItemSaveRequest implements Serializable {
		@Serial
		private static final long serialVersionUID = 1L;

		@Schema(description = "شناسه ردیف آنالیز آزمایشگاه (در صورت ارسال، اطلاعات عیارها و بشکه‌ها از آن خوانده می‌شود)")
		private Long qcAnalysisItemId;

		@Schema(description = "شناسه محل بارگیری")
		private Long loadingPlaceId;

		private Integer rowNo;
		private String barrelRange;
		private Integer barrelCount;
		private BigDecimal grossWetWeight;
		private BigDecimal barrelWeight;
		private BigDecimal netWetWeight;
		private Boolean hasSulfur;
		private Boolean withSelenium;
		private Boolean isSellable;
		private BigDecimal netDryWeight;
		private BigDecimal offeringTonnageMt;
		private BigDecimal unitPriceRial;
		private BigDecimal barrelPricePerKg;
		private BigDecimal finalPricePerKg;

		private BigDecimal moisturePct;
		private BigDecimal auPct;
		private BigDecimal auKg;
		private BigDecimal agPct;
		private BigDecimal agKg;
		private BigDecimal sePct;
		private BigDecimal seKg;
		private BigDecimal cuPct;
		private BigDecimal moPct;
	}
}
