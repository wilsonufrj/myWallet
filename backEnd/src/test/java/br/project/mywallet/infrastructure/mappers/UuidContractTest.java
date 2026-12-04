package br.project.mywallet.infrastructure.mappers;

import br.project.mywallet.application.dto.UserDTO;
import br.project.mywallet.domain.model.User;
import br.project.mywallet.support.MapperConfig;
import br.project.mywallet.support.TestData;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitConfig(MapperConfig.class)
class UuidContractTest {
    @Autowired private WalletMapper walletMapper;
    @Autowired private MonthMapper monthMapper;
    @Autowired private TransactionMapper transactionMapper;
    @Autowired private UserMapper userMapper;

    @Test
    void toEntity_ShouldGenerateNewUuidsAndIgnoreClientIdentifiersForEveryEntity() {
        var wallet = TestData.wallet();
        var month = TestData.month();
        var transaction = TestData.transaction();
        var user = new User(1L, "Ana", "ana@example.com", null);
        var newWallet = walletMapper.toEntity(walletMapper.toDTO(wallet));
        var newMonth = monthMapper.toEntity(monthMapper.toDTO(month));
        var newTransaction = transactionMapper.toEntity(transactionMapper.toDTO(transaction));
        var newUser = userMapper.toEntity(userMapper.toDTO(user));
        assertNotNull(newWallet.getUuid());
        assertNotNull(newMonth.getUuid());
        assertNotNull(newTransaction.getUuid());
        assertNotNull(newUser.getUuid());
        assertNotEquals(wallet.getUuid(), newWallet.getUuid());
        assertNotEquals(month.getUuid(), newMonth.getUuid());
        assertNotEquals(transaction.getUuid(), newTransaction.getUuid());
        assertNotEquals(user.getUuid(), newUser.getUuid());
        assertNull(newWallet.getId());
        assertNull(newMonth.getId());
        assertNull(newTransaction.getId());
        assertNull(newUser.getId());
        assertEquals(4, newWallet.getUuid().version());
    }

    @Test
    void serialization_ShouldExposeOnlyPublicIdentifiersInAllDtosAndEntities() {
        var json = new ObjectMapper().findAndRegisterModules()
                .disable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var wallet = TestData.wallet();
        var month = TestData.month();
        var transaction = TestData.transaction();
        var user = new User(1L, "Ana", "ana@example.com", null);
        for (Object value : new Object[]{wallet, month, transaction, user,
                walletMapper.toDTO(wallet), monthMapper.toDTO(month),
                transactionMapper.toDTO(transaction), userMapper.toDTO(user)}) {
            JsonNode node = json.valueToTree(value);
            assertTrue(node.hasNonNull("uuid"));
            UUID.fromString(node.get("uuid").asText());
            assertNoInternalIds(node);
        }
        UserDTO dto = json.convertValue(java.util.Map.of("id", 42, "uuid", user.getUuid()), UserDTO.class);
        assertEquals(user.getUuid(), dto.getUuid());
    }

    private void assertNoInternalIds(JsonNode node) {
        assertFalse(node.has("id"), node.toString());
        node.forEach(this::assertNoInternalIds);
    }
}
