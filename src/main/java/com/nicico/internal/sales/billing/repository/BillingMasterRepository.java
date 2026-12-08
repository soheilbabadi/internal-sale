package com.nicico.internal.sales.billing.repository;

import com.nicico.internal.sales.billing.model.BillingMasterModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface BillingMasterRepository extends JpaRepository<BillingMasterModel, UUID>, JpaSpecificationExecutor<BillingMasterModel> {

}
