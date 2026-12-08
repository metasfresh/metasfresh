package de.metas.acct.gljournal_sap;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.JsonObjectMapperHolder;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TaxSOPOTypeTest
{
	@Test
	void jsonRoundTrip() throws Exception
	{
		final ObjectMapper jsonObjectMapper = JsonObjectMapperHolder.newJsonObjectMapper();

		assertThat(jsonObjectMapper.writeValueAsString(TaxSOPOType.SALES)).isEqualTo("\"S\"");
		assertThat(jsonObjectMapper.writeValueAsString(TaxSOPOType.PURCHASE)).isEqualTo("\"P\"");
		assertThat(jsonObjectMapper.readValue("\"S\"", TaxSOPOType.class)).isEqualTo(TaxSOPOType.SALES);
		assertThat(jsonObjectMapper.readValue("\"P\"", TaxSOPOType.class)).isEqualTo(TaxSOPOType.PURCHASE);
	}

	@Test
	void codes()
	{
		assertThat(TaxSOPOType.SALES.getCode()).isEqualTo("S");
		assertThat(TaxSOPOType.PURCHASE.getCode()).isEqualTo("P");
		assertThat(TaxSOPOType.ofCode("S")).isEqualTo(TaxSOPOType.SALES);
		assertThat(TaxSOPOType.ofNullableCode("P")).isEqualTo(TaxSOPOType.PURCHASE);
	}

	@Test
	void nullHandling()
	{
		assertThat(TaxSOPOType.ofNullableCode(null)).isNull();
		assertThat(TaxSOPOType.toCodeOrNull(null)).isNull();
		assertThat(TaxSOPOType.toCodeOrNull(TaxSOPOType.SALES)).isEqualTo("S");
	}

	@Test
	void isSales()
	{
		assertThat(TaxSOPOType.SALES.isSales()).isTrue();
		assertThat(TaxSOPOType.PURCHASE.isSales()).isFalse();
	}

	@Test
	void isPurchase()
	{
		assertThat(TaxSOPOType.PURCHASE.isPurchase()).isTrue();
		assertThat(TaxSOPOType.SALES.isPurchase()).isFalse();
	}
}
