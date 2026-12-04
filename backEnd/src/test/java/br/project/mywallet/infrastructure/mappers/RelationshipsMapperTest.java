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
}
