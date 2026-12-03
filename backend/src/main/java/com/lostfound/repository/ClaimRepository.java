package com.lostfound.repository;

import com.lostfound.model.Claim;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ClaimRepository extends JpaRepository<Claim, Integer> {
    List<Claim> findByOrderByIdDesc();

    List<Claim> findByClaimantEmailIgnoreCaseOrderByIdDesc(String claimantEmail);

    @Query("SELECT COALESCE(MAX(c.id), 0) FROM Claim c")
    int findMaxId();
}
