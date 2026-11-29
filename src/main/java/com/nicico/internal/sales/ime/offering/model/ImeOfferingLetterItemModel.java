package com.nicico.internal.sales.ime.offering.model;

import com.nicico.internal.sales.config.BaseClassModel;
import com.nicico.internal.sales.loading.model.LoadingPlaceModel;
import com.nicico.internal.sales.pricing.model.QCAnalysisItemModel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import lombok.experimental.Accessors;
import org.hibernate.envers.Audited;

import javax.persistence.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

@Audited
@Schema(description = "آیتم‌های نامه عرضه به بورس کالا (متکی به ردیف آنالیز آزمایشگاه)")
@Entity
@Table(name = "T_INS_IME_OFFERING_ITEM")
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
@Accessors(chain = true)
public class ImeOfferingLetterItemModel extends BaseClassModel implements Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_IME_OFFERING_ITEM")
	@SequenceGenerator(name = "SEQ_IME_OFFERING_ITEM", sequenceName = "SEQ_IME_OFFERING_ITEM", allocationSize = 1)
	private Long id;

	@Schema(description = "شناسه مستر نامه عرضه")
	@Column(name = "F_OFFERING_MASTER_ID", nullable = false)
	private Long offeringMasterId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "F_OFFERING_MASTER_ID", insertable = false, updatable = false)
	private ImeOfferingLetterMasterModel offeringMaster;

	@Schema(description = "شناسه ردیف آنالیز آزمایشگاه متناظر (اختیاری - در صورت وجود اطلاعات از آن خوانده می‌شود)")
	@Column(name = "F_QC_ANALYSIS_ITEM_ID")
	private Long qcAnalysisItemId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "F_QC_ANALYSIS_ITEM_ID", insertable = false, updatable = false)
	private QCAnalysisItemModel qcAnalysisItem;

	@Schema(description = "شناسه محل بارگیری")
	@Column(name = "F_LOADING_PLACE_ID")
	private Long loadingPlaceId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "F_LOADING_PLACE_ID", insertable = false, updatable = false)
	private LoadingPlaceModel loadingPlace;

	@Schema(description = "شماره ردیف در نامه عرضه")
	@Column(name = "N_ROW_NO")
	private Integer rowNo;

	@Schema(description = "شماره بشکه از - تا")
	@Column(name = "C_BARREL_RANGE", length = 100)
	private String barrelRange;

	@Schema(description = "تعداد کل بشکه‌ها")
	@Column(name = "N_BARREL_COUNT")
	private Integer barrelCount;

	@Schema(description = "وزن ناخالص مرطوب (Gross Wet Weight - کیلوگرم)")
	@Column(name = "N_GROSS_WET_WEIGHT", precision = 19, scale = 3)
	private BigDecimal grossWetWeight;

	@Schema(description = "وزن بشکه / کانتینر (Barrel Weight - کیلوگرم)")
	@Column(name = "N_BARREL_WEIGHT", precision = 19, scale = 3)
	private BigDecimal barrelWeight;

	@Schema(description = "وزن خالص مرطوب (Net Wet Weight - کیلوگرم)")
	@Column(name = "N_NET_WET_WEIGHT", precision = 19, scale = 3)
	private BigDecimal netWetWeight;

	@Schema(description = "دارای گوگرد / با گوگرد (true) یا بی‌گوگرد (false)")
	@Column(name = "B_HAS_SULFUR")
	private Boolean hasSulfur = Boolean.TRUE;

	@Schema(description = "با سلنیوم (true) یا بدون سلنیوم (false)")
	@Column(name = "B_WITH_SELENIUM")
	private Boolean withSelenium = Boolean.TRUE;

	@Schema(description = "قابل فروش بودن پارت / لات")
	@Column(name = "B_IS_SELLABLE")
	private Boolean isSellable = Boolean.TRUE;

	@Schema(description = "وزن خالص خشک (Net Dry Weight - کیلوگرم)")
	@Column(name = "N_NET_DRY_WEIGHT", precision = 19, scale = 3)
	private BigDecimal netDryWeight;

	@Schema(description = "درصد رطوبت (H2O %)")
	@Column(name = "N_MOISTURE_PCT", precision = 10, scale = 4)
	private BigDecimal moisturePct;

	@Schema(description = "عیار طلا (Au %)")
	@Column(name = "N_AU_PCT", precision = 10, scale = 4)
	private BigDecimal auPct;

	@Schema(description = "فلز محتوی طلا (کیلوگرم)")
	@Column(name = "N_AU_KG", precision = 19, scale = 3)
	private BigDecimal auKg;

	@Schema(description = "عیار نقره (Ag %)")
	@Column(name = "N_AG_PCT", precision = 10, scale = 4)
	private BigDecimal agPct;

	@Schema(description = "فلز محتوی نقره (کیلوگرم)")
	@Column(name = "N_AG_KG", precision = 19, scale = 3)
	private BigDecimal agKg;

	@Schema(description = "عیار سلنیوم (Se %)")
	@Column(name = "N_SE_PCT", precision = 10, scale = 4)
	private BigDecimal sePct;

	@Schema(description = "فلز محتوی سلنیوم (کیلوگرم)")
	@Column(name = "N_SE_KG", precision = 19, scale = 3)
	private BigDecimal seKg;

	@Schema(description = "عیار مس (Cu %)")
	@Column(name = "N_CU_PCT", precision = 10, scale = 4)
	private BigDecimal cuPct;

	@Schema(description = "عیار مولیبدن (Mo %)")
	@Column(name = "N_MO_PCT", precision = 10, scale = 4)
	private BigDecimal moPct;

	@Schema(description = "وزن عرضه لات در بورس کالا (تن - رند شده)")
	@Column(name = "N_OFFERING_TONNAGE_MT", precision = 19, scale = 3)
	private BigDecimal offeringTonnageMt;

	@Schema(description = "قیمت واحد پایه (ریال بر کیلوگرم)")
	@Column(name = "N_UNIT_PRICE_RIAL", precision = 19, scale = 2)
	private BigDecimal unitPriceRial;

	@Schema(description = "بهای بشکه در هر کیلوگرم (ریال)")
	@Column(name = "N_BARREL_PRICE_PER_KG", precision = 19, scale = 2)
	private BigDecimal barrelPricePerKg;

	@Schema(description = "قیمت نهایی هر کیلوگرم با بسته بندی (ریال)")
	@Column(name = "N_FINAL_PRICE_PER_KG", precision = 19, scale = 2)
	private BigDecimal finalPricePerKg;

	@Lob
//	@Convert(converter = com.nicico.internal.sales.config.converter.JsonBlobToMapConverter.class)
	@Schema(description = "متادیتای محاسبات و فرمول‌ها به صورت Map و ذخیره‌سازی در قالب BLOB")
	@Column(name = "B_CALCULATION_METADATA")
	private java.util.Map<String, Object> calculationMetadata;
}
