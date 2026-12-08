package com.nicico.internal.sales.billing.service;

import com.nicico.copper.common.dto.search.SearchDTO;
import com.nicico.internal.sales.billing.dto.BillingTradeExtractDto;

public interface BillingDataProviderService {
	SearchDTO.SearchRs<BillingTradeExtractDto.Info> searchBillingStartDataProvider(SearchDTO.SearchRq request);
}
