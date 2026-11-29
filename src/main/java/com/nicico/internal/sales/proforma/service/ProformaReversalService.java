package com.nicico.internal.sales.proforma.service;

import com.nicico.internal.sales.proforma.dto.ProformaReversalData;

public interface ProformaReversalService {

	ProformaReversalData updateExtraBillProformaPercent(Long contractNo);



	ProformaReversalData updateProformaGaamPercent(Long contractNo);

}
