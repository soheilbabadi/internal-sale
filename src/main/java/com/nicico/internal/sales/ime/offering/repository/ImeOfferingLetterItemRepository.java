package com.nicico.internal.sales.ime.offering.repository;

import com.nicico.internal.sales.ime.offering.model.ImeOfferingLetterItemModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ImeOfferingLetterItemRepository extends JpaRepository<ImeOfferingLetterItemModel, Long>, JpaSpecificationExecutor<ImeOfferingLetterItemModel> {
	List<ImeOfferingLetterItemModel> findByOfferingMasterIdOrderByRowNoAsc(Long offeringMasterId);
}
