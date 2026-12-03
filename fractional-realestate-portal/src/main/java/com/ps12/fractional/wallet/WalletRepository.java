package com.ps12.fractional.wallet;

import java.math.BigDecimal;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * JPA repository retained for M1 registration flow (walletRepository.save),
 * with atomic SQL helpers used by the S2 wallet service.
 */
public interface WalletRepository extends JpaRepository<Wallet, Long> {

    @Query(value = "SELECT balance FROM wallets WHERE user_id = :userId", nativeQuery = true)
    BigDecimal balance(@Param("userId") Long userId);

    @Modifying
    @Query(value = "UPDATE wallets SET balance = balance + :amount, version = version + 1 WHERE user_id = :userId",
           nativeQuery = true)
    int credit(@Param("userId") Long userId, @Param("amount") BigDecimal amount);

    @Modifying
    @Query(value = "UPDATE wallets SET balance = balance - :amount, version = version + 1 WHERE user_id = :userId AND balance >= :amount",
           nativeQuery = true)
    int debitIfEnough(@Param("userId") Long userId, @Param("amount") BigDecimal amount);
}
