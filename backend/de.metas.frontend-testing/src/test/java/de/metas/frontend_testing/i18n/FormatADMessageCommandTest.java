package de.metas.frontend_testing.i18n;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.JsonObjectMapperHolder;
import de.metas.i18n.AdMessageKey;
import de.metas.i18n.IMsgBL;
import de.metas.util.Services;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class FormatADMessageCommandTest
{
	private IMsgBL msgBL;
	private ObjectMapper jsonMapper;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		msgBL = Services.get(IMsgBL.class);
		jsonMapper = JsonObjectMapperHolder.newJsonObjectMapper();
	}

	@Test
	public void formatsTheMessageWithItsParameters()
	{
		final FormatADMessageCommand.Response response = FormatADMessageCommand.builder()
				.msgBL(msgBL)
				.request(FormatADMessageCommand.Request.builder().adMessage(AdMessageKey.of("Some.Message")).adLanguage("en_US").param("3").param("A-1, A-2").build())
				.build()
				.execute();

		assertThat(response.getText()).isEqualTo("Some.Message - 3, A-1, A-2");
	}

	@Test
	public void request_fromJson() throws Exception
	{
		final FormatADMessageCommand.Request request = jsonMapper.readValue("{\"adMessage\":\"Some.Message\",\"adLanguage\":\"de_DE\",\"params\":[\"3\",10]}", FormatADMessageCommand.Request.class);

		assertThat(request).isEqualTo(FormatADMessageCommand.Request.builder().adMessage(AdMessageKey.of("Some.Message")).adLanguage("de_DE").param("3").param(10).build());
	}
}
