package de.metas.frontend_testing.doc_outbound;

import de.metas.document.archive.DocOutboundLogId;
import de.metas.document.archive.model.I_C_Doc_Outbound_Log;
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
	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
	}

	private static I_C_Doc_Outbound_Log createLog(final boolean isActive)
	{
		final I_C_Doc_Outbound_Log log = InterfaceWrapperHelper.newInstance(I_C_Doc_Outbound_Log.class);
		log.setIsActive(isActive);
		InterfaceWrapperHelper.saveRecord(log);
		return log;
	}

	private static void setActive(final boolean active, final Integer... ids)
	{
		final List<DocOutboundLogId> logIds = Arrays.stream(ids).map(DocOutboundLogId::ofRepoId).collect(Collectors.toList());
		SetDocOutboundLogActiveCommand.builder()
				.request(SetDocOutboundLogActiveCommand.Request.builder().docOutboundLogIds(logIds).active(active).build())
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
}
