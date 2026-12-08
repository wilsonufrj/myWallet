package br.project.mywallet.infrastructure.persistence;

import br.project.mywallet.domain.model.FinancialAnalysis;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface IFinancialAnalysisRepository extends JpaRepository<FinancialAnalysis, Long> {
    @Query("select a from FinancialAnalysis a left join a.month m left join m.wallet mw left join mw.owner mo "
            + "left join a.walletYear y left join y.wallet yw left join yw.owner yo "
            + "where a.sourceFingerprint = :fingerprint and "
            + "((m.uuid = :target and mo.uuid = :owner) or (y.uuid = :target and yo.uuid = :owner))")
    Optional<FinancialAnalysis> findOwned(@Param("target") UUID target, @Param("owner") UUID owner,
            @Param("fingerprint") String fingerprint);

    @Modifying
    @Query(value = """
            INSERT INTO financial_analysis (uuid, month_id, wallet_year_id, source_fingerprint, generated_at, content)
            SELECT :uuid, m.id, NULL, :fingerprint, :generatedAt, :content
            FROM month m JOIN wallet w ON w.id = m.wallet_id JOIN users u ON u.id = w.user_id
            WHERE m.uuid = :target AND u.uuid = :owner
            ON CONFLICT (month_id, source_fingerprint) DO NOTHING
            """, nativeQuery = true)
    int insertMonth(@Param("uuid") UUID uuid, @Param("target") UUID target, @Param("owner") UUID owner,
            @Param("fingerprint") String fingerprint, @Param("generatedAt") Instant generatedAt, @Param("content") String content);

    @Modifying
    @Query(value = """
            INSERT INTO financial_analysis (uuid, month_id, wallet_year_id, source_fingerprint, generated_at, content)
            SELECT :uuid, NULL, y.id, :fingerprint, :generatedAt, :content
            FROM wallet_year y JOIN wallet w ON w.id = y.wallet_id JOIN users u ON u.id = w.user_id
            WHERE y.uuid = :target AND u.uuid = :owner
            ON CONFLICT (wallet_year_id, source_fingerprint) DO NOTHING
            """, nativeQuery = true)
    int insertYear(@Param("uuid") UUID uuid, @Param("target") UUID target, @Param("owner") UUID owner,
            @Param("fingerprint") String fingerprint, @Param("generatedAt") Instant generatedAt, @Param("content") String content);
}
