package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.support.TestData;
import br.project.mywallet.support.MapperConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitConfig(MapperConfig.class)
class RelationshipsMapperTest {
    @Autowired private WalletMapper mapper;

    @Test
    void mapBidirectionalGraph_ShouldPreserveReferencesWithoutRecursion() throws Exception {
        var transaction = TestData.transaction();
        var month = transaction.getMonth();
        var wallet = month.getWallet();
        wallet.setMonths(List.of(month));
        month.setTransactions(List.of(transaction));
        var dto = mapper.toDTO(wallet);
        assertEquals(wallet.getUuid(), dto.getMonths().get(0).getWallet().getUuid());
        var transactionDTO = dto.getMonths().get(0).getTransactions().get(0);
        assertEquals(month.getUuid(), transactionDTO.getMonth().getUuid());
        assertNull(transactionDTO.getMonth().getTransactions());
        assertNull(transactionDTO.getMonth().getWallet().getMonths());
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(dto);
        assertTrue(json.contains("NUBANK"));
        assertTrue(json.contains("Wilson"));
    }

    @Test
    void mapWalletWithCreditCards_ShouldExposeCardsAndLimitNestedWalletsWithoutRecursion() throws Exception {
        var transaction = TestData.transaction();
        var month = transaction.getMonth();
        var wallet = month.getWallet();
        wallet.setMonths(List.of(month));
        month.setTransactions(List.of(transaction));
        var first = new br.project.mywallet.domain.model.CreditCard();
        first.setName("First card");
        first.setWallet(wallet);
        transaction.setCreditCard(first);
        transaction.attachToCreditCard();
        var second = new br.project.mywallet.domain.model.CreditCard();
        second.setName("Second card");
        second.setWallet(wallet);

        var dto = mapper.toDTO(wallet);
        assertEquals(2, dto.getCreditCards().size());
        assertEquals(first.getUuid(), dto.getCreditCards().get(0).getUuid());
        assertEquals(second.getUuid(), dto.getCreditCards().get(1).getUuid());
        var nestedWallet = dto.getCreditCards().get(0).getWallet();
        assertEquals(wallet.getUuid(), nestedWallet.getUuid());
        assertNull(nestedWallet.getMonths());
        assertNull(nestedWallet.getCreditCards());
        assertNull(dto.getMonths().get(0).getWallet().getCreditCards());
        assertNull(dto.getCreditCards().get(0).getTransactions().get(0).getMonth().getWallet().getCreditCards());
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(dto);
        assertTrue(json.contains("First card"));
        assertTrue(json.contains("Second card"));
        assertTrue(mapper.toEntity(dto).getCreditCards().isEmpty());
    }
}
