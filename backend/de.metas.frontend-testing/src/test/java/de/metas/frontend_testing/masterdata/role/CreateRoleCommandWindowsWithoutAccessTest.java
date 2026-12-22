package de.metas.frontend_testing.masterdata.role;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import de.metas.JsonObjectMapperHolder;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.mobile.application.repository.MobileApplicationInfoRepository;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pins how {@code roles.<id>.windowsWithoutAccess} is read: the Playwright spec
 * {@code record-access-for-attachments-and-comments.spec.js} sends the window ID as a JSON string (a JSON number is rejected by Identifier).
 */
public class CreateRoleCommandWindowsWithoutAccessTest
{
	private final ObjectMapper jsonMapper = JsonObjectMapperHolder.sharedJsonObjectMapper();

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	public void jsonNumbers_areRejected()
	{
		// Rejecting a JSON number is intentional, to pin that: Identifier is created from a string only, so callers must send window IDs as JSON strings.
		assertThatThrownBy(() -> jsonMapper.readValue("{\"windowsWithoutAccess\":[123]}", JsonCreateRoleRequest.class))
				.isInstanceOf(MismatchedInputException.class);
	}

	@Test
	public void jsonStrings_areDeserializedAsIdentifiers() throws Exception
	{
		final JsonCreateRoleRequest request = jsonMapper.readValue("{\"windowsWithoutAccess\":[\"123\"]}", JsonCreateRoleRequest.class);

		assertThat(request.getWindowsWithoutAccess()).containsExactly(Identifier.ofString("123"));
	}

	@Test
	public void nonNumericWindow_failsNamingTheField()
	{
		final JsonCreateRoleRequest request = JsonCreateRoleRequest.builder()
				.includedRoles(Collections.emptyList())
				.windowsWithoutAccess(Collections.singletonList(Identifier.ofString("notAWindow")))
				.build();

		assertThatThrownBy(() -> CreateRoleCommand.builder()
				.mobileApplicationInfoRepository(new MobileApplicationInfoRepository())
				.context(new MasterdataContext())
				.request(request)
				.identifier(Identifier.ofString("role1"))
				.build()
				.execute())
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("windowsWithoutAccess")
				.hasMessageContaining("notAWindow");
	}
}
