package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.process.PInstanceId;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_PInstance_Para;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

public class CTSendLookupTest
{
	private CTSendLookup lookup;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		lookup = new CTSendLookup();
	}

	private static I_CT_Send newSend(final int pInstanceId)
	{
		final I_CT_Send send = InterfaceWrapperHelper.newInstance(I_CT_Send.class);
		send.setAD_PInstance_ID(pInstanceId);
		InterfaceWrapperHelper.saveRecord(send);
		return send;
	}

	@Test
	public void foundByColumn()
	{
		newSend(0);
		final I_CT_Send send = newSend(555);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(555)))
				.get().extracting(I_CT_Send::getCT_Send_ID).isEqualTo(send.getCT_Send_ID());
	}

	@Test
	public void foundByRecordIdParameter_storedAsNumber()
	{
		final I_CT_Send send = newSend(0); // callback beat the write of CT_Send.AD_PInstance_ID

		final I_AD_PInstance_Para para = InterfaceWrapperHelper.newInstanceOutOfTrx(I_AD_PInstance_Para.class);
		para.setAD_PInstance_ID(777);
		para.setSeqNo(10);
		para.setParameterName("Record_ID");
		para.setP_Number(BigDecimal.valueOf(send.getCT_Send_ID()));
		InterfaceWrapperHelper.saveRecord(para);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(777)))
				.get().extracting(I_CT_Send::getCT_Send_ID).isEqualTo(send.getCT_Send_ID());
	}

	@Test
	public void columnWinsOverParameter()
	{
		final I_CT_Send byColumn = newSend(888);
		final I_CT_Send other = newSend(0);

		final I_AD_PInstance_Para para = InterfaceWrapperHelper.newInstanceOutOfTrx(I_AD_PInstance_Para.class);
		para.setAD_PInstance_ID(888);
		para.setParameterName("Record_ID");
		para.setP_Number(BigDecimal.valueOf(other.getCT_Send_ID()));
		InterfaceWrapperHelper.saveRecord(para);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(888)))
				.get().extracting(I_CT_Send::getCT_Send_ID).isEqualTo(byColumn.getCT_Send_ID());
	}

	@Test
	public void noMatch_empty()
	{
		newSend(555);
		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(999))).isEmpty();
	}

	@Test
	public void parameterPointsToMissingSend_empty()
	{
		final I_AD_PInstance_Para para = InterfaceWrapperHelper.newInstanceOutOfTrx(I_AD_PInstance_Para.class);
		para.setAD_PInstance_ID(666);
		para.setParameterName("Record_ID");
		para.setP_Number(BigDecimal.valueOf(424242));
		InterfaceWrapperHelper.saveRecord(para);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(666))).isEmpty();
	}
}
