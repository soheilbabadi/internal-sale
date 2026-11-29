package com.nicico.internal.sales.export.repository;

import com.nicico.internal.sales.export.enums.EntityTypeEnum;
import com.nicico.internal.sales.export.model.ExportNotificationConfigModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ExportNotificationConfigRepository extends
		JpaRepository<ExportNotificationConfigModel, Long>,
		JpaSpecificationExecutor<ExportNotificationConfigModel> {

	Optional<ExportNotificationConfigModel> findByEntityType(EntityTypeEnum entityType);

	@Query(value = """
			SELECT * FROM T_INS_EXPORT_NOTIFICATION_CONFIG 
			WHERE C_ENTITY_TYPE = 'PROFORMA'
			""", nativeQuery = true)
	Optional<ExportNotificationConfigModel> findProformaConfig();

	@Query(value = """
			SELECT *
			FROM T_INS_EXPORT_NOTIFICATION_CONFIG
			WHERE C_ENTITY_TYPE = 'LETTER_OF_CREDIT'
			""", nativeQuery = true)
	Optional<ExportNotificationConfigModel> findLetterOfCreditConfig();

	@Query(value = """
			SELECT *
			FROM T_INS_EXPORT_NOTIFICATION_CONFIG
			WHERE C_ENTITY_TYPE = 'SALES_SLIP'
			""", nativeQuery = true)
	Optional<ExportNotificationConfigModel> findSalesSlipConfig();

	@Query(value = """
			SELECT *
			FROM T_INS_EXPORT_NOTIFICATION_CONFIG
			WHERE C_ENTITY_TYPE = 'CUSTOMER'
			""", nativeQuery = true)
	Optional<ExportNotificationConfigModel> findCustomerConfig();

	@Query(value = """
			SELECT *
			FROM T_INS_EXPORT_NOTIFICATION_CONFIG
			WHERE C_ENTITY_TYPE = 'BANK'
			""", nativeQuery = true)
	Optional<ExportNotificationConfigModel> findBankConfig();

	@Query(value = """
			SELECT *
			FROM T_INS_EXPORT_NOTIFICATION_CONFIG
			WHERE C_ENTITY_TYPE = 'GOODS'
			""", nativeQuery = true)
	Optional<ExportNotificationConfigModel> findGoodsConfig();
}