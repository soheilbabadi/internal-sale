package com.nicico.internal.sales.goods.special.service;

public interface OfferTextProcess {
	String findDescriptionByPaymentCode(String paymentCode);

	String getSeleniumPercent(String text);

	String getBasketNumber(String text);

	String hasSelenium(String offerText);

	String extractLotNumber(String offerText);

	String findDescriptionByTradId(long tradeId);

	boolean containsMetalPercentage(String offerText);

	double getCommission(String text);
}
