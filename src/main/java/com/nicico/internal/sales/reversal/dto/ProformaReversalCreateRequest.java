package com.nicico.internal.sales.reversal.dto;

import com.nicico.internal.sales.proforma.enums.ProformaIssueType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ProformaReversalCreateRequest implements Serializable {
	@Serial
	private static final long serialVersionUID = -1759931369880058605L;


	private Long contractNo;
	private Long tradeId;
	private BigDecimal totalWeight;
	private List<BigDecimal> parts;
	private boolean isPreciousMetal;
	private BigDecimal netWeight;
	private Date orderDate;
	private ProformaIssueType proformaIssueType;
	private Integer deadlineDays;

	private List<String> exitsProformaNo;
	private Long masterId;
}
