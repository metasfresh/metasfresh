package de.metas.frontend_testing.masterdata.sales_order;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.google.common.collect.ImmutableList;
import de.metas.JsonObjectMapperHolder;
import de.metas.frontend_testing.masterdata.Identifier;
import de.metas.frontend_testing.masterdata.MasterdataContext;
import de.metas.handlingunits.picking.job_schedule.service.PickingJobScheduleService;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pins how {@code salesOrders.<id>.organisation} and {@code salesOrders.<id>.active} are read, and that both are refused together with lines:
 * such an order is created as a header only.
 */
public class SalesOrderCreateCommandOrganisationTest
{
	private final ObjectMapper jsonMapper = JsonObjectMapperHolder.sharedJsonObjectMapper();

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	@Test
	public void organisation_isReadAsIdentifier() throws Exception
	{
		final JsonSalesOrderCreateRequest request = jsonMapper.readValue(toJson("\"org2\""), JsonSalesOrderCreateRequest.class);
		assertThat(request.getOrganisation()).isEqualTo(Identifier.ofString("org2"));

		// Rejecting a JSON number is intentional: `organisation` is a key of the request's `orgs`, never an AD_Org_ID.
		assertThatThrownBy(() -> jsonMapper.readValue(toJson("1000000"), JsonSalesOrderCreateRequest.class))
				.isInstanceOf(MismatchedInputException.class);
	}

	@Test
	public void organisationWithLines_failsNamingTheField()
	{
		assertThatThrownBy(() -> execute(requestWithOneLine().organisation(Identifier.ofString("org2")).build()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("organisation")
				.hasMessageContaining("lines");
	}

	@Test
	public void inactiveWithLines_failsNamingTheField()
	{
		assertThatThrownBy(() -> execute(requestWithOneLine().active(false).build()))
				.isInstanceOf(AdempiereException.class)
				.hasMessageContaining("active")
				.hasMessageContaining("lines");
	}

	private static String toJson(final String organisationJson)
	{
		return "{\"organisation\":" + organisationJson + ",\"bpartner\":\"bp\",\"warehouse\":\"wh\",\"datePromised\":\"2027-01-15T10:00:00Z\",\"lines\":[]}";
	}

	private static JsonSalesOrderCreateRequest.JsonSalesOrderCreateRequestBuilder requestWithOneLine()
	{
		return JsonSalesOrderCreateRequest.builder()
				.bpartner(Identifier.ofString("bp"))
				.warehouse(Identifier.ofString("wh"))
				.datePromised(ZonedDateTime.parse("2027-01-15T10:00:00Z"))
				.lines(ImmutableList.of(JsonSalesOrderCreateRequest.Line.builder()
						.product(Identifier.ofString("product"))
						.qty(BigDecimal.ONE)
						.build()));
	}

	private static void execute(final JsonSalesOrderCreateRequest request)
	{
		SalesOrderCreateCommand.builder()
				.pickingJobScheduleService(PickingJobScheduleService.newInstanceForUnitTesting())
				.context(new MasterdataContext())
				.request(request)
				.identifier(Identifier.ofString("so1"))
				.build()
				.execute();
	}
}
