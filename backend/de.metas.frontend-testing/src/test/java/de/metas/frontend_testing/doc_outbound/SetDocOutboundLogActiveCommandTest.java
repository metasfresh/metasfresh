package de.metas.frontend_testing.doc_outbound;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.metas.JsonObjectMapperHolder;
import de.metas.document.archive.DocOutboundLogId;
import de.metas.document.archive.api.IDocOutboundDAO;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class SetDocOutboundLogActiveCommandTest
{
	private IDocOutboundDAO docOutboundDAO;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		docOutboundDAO = Services.get(IDocOutboundDAO.class);
	}

	private static I_C_Doc_Outbound_Log createLog(final boolean isActive)
	{
		final I_C_Doc_Outbound_Log log = InterfaceWrapperHelper.newInstance(I_C_Doc_Outbound_Log.class);
		log.setIsActive(isActive);
		InterfaceWrapperHelper.saveRecord(log);
		return log;
	}

	private void setActive(final boolean isActive, final Integer... ids)
	{
		final List<DocOutboundLogId> logIds = Arrays.stream(ids).map(DocOutboundLogId::ofRepoId).collect(Collectors.toList());
		SetDocOutboundLogActiveCommand.builder()
				.docOutboundDAO(docOutboundDAO)
				.request(SetDocOutboundLogActiveCommand.Request.builder().docOutboundLogIds(logIds).isActive(isActive).build())
				.build()
				.execute();
	}

	private static boolean isActive(final I_C_Doc_Outbound_Log log)
	{
		InterfaceWrapperHelper.refresh(log);
		return log.isActive();
	}

	@Test
	public void setsRowsInactive_andBackToActive_leavingOthersUntouched()
	{
		final I_C_Doc_Outbound_Log log1 = createLog(true);
		final I_C_Doc_Outbound_Log log2 = createLog(true);
		final I_C_Doc_Outbound_Log other = createLog(true);

		setActive(false, log1.getC_Doc_Outbound_Log_ID(), log2.getC_Doc_Outbound_Log_ID());

		assertThat(isActive(log1)).isFalse();
		assertThat(isActive(log2)).isFalse();
		assertThat(isActive(other)).isTrue();

		setActive(true, log1.getC_Doc_Outbound_Log_ID(), log2.getC_Doc_Outbound_Log_ID());

		assertThat(isActive(log1)).isTrue();
		assertThat(isActive(log2)).isTrue();
	}

	@Test
	public void unknownId_fails()
	{
		assertThatThrownBy(() -> setActive(false, 999999))
				.hasMessageContaining("999999");
	}

	@Test
	public void request_jsonKeyIsActive() throws Exception
	{
		final ObjectMapper mapper = JsonObjectMapperHolder.newJsonObjectMapper();

		final SetDocOutboundLogActiveCommand.Request request = mapper.readValue("{\"docOutboundLogIds\":[7],\"active\":true}", SetDocOutboundLogActiveCommand.Request.class);

		assertThat(request.isActive()).isTrue();
		assertThat(request.getDocOutboundLogIds()).containsExactly(DocOutboundLogId.ofRepoId(7));
		assertThat(mapper.writeValueAsString(request)).isEqualTo("{\"docOutboundLogIds\":[7],\"active\":true}");
	}
}
