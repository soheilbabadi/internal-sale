package com.nicico.internal.sales.ime.offering.model;

import com.nicico.internal.sales.config.BaseClassModel;
import com.nicico.internal.sales.goods.model.GoodsModel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import lombok.experimental.Accessors;
import org.hibernate.envers.Audited;

import javax.persistence.*;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Audited
@Schema(description = "مستر نامه عرضه به بورس کالا")
@Entity
@Table(name = "T_INS_IME_OFFERING_MASTER")
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@AllArgsConstructor
@NoArgsConstructor
@Accessors(chain = true)
public class ImeOfferingLetterMasterModel extends BaseClassModel implements Serializable {

	@Serial
	private static final long serialVersionUID = 1L;

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_IME_OFFERING_MASTER")
	@SequenceGenerator(name = "SEQ_IME_OFFERING_MASTER", sequenceName = "SEQ_IME_OFFERING_MASTER", allocationSize = 1)
	private Long id;

	@Schema(description = "شماره اندیکاتور نامه عرضه")
	@Column(name = "C_INDICATOR_NO", length = 100, nullable = false)
	private String indicatorNo;

	@Schema(description = "شناسه کالا")
	@Column(name = "N_GOODS_ID", nullable = false)
	private Long goodsId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "N_GOODS_ID", insertable = false, updatable = false)
	private GoodsModel goods;

	@Schema(description = "تاریخ عرضه در بورس (میلادی)")
	@Temporal(TemporalType.DATE)
	@Column(name = "D_OFFER_DATE")
	private Date offerDate;

	@Schema(description = "تاریخ عرضه در بورس (شمسی)")
	@Column(name = "C_PERSIAN_OFFER_DATE", length = 20)
	private String persianOfferDate;

	@Schema(description = "وضعیت نامه (DRAFT, FINALIZED)")
	@Column(name = "C_STATUS", length = 30, nullable = false)
	private String status = "DRAFT";

	public boolean isFinalized() {
		return "FINALIZED".equalsIgnoreCase(this.status);
	}
}
