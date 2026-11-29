package com.nicico.internal.sales.ime.offering.repository;

import com.nicico.internal.sales.ime.offering.model.ImeOfferingLetterMasterModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ImeOfferingLetterMasterRepository extends JpaRepository<ImeOfferingLetterMasterModel, Long>, JpaSpecificationExecutor<ImeOfferingLetterMasterModel> {
	Optional<ImeOfferingLetterMasterModel> findByIndicatorNo(String indicatorNo);
}
