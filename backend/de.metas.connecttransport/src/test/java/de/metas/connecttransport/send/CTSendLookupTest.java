package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.organization.OrgId;
import de.metas.process.PInstanceId;
import de.metas.util.Services;
import org.adempiere.model.InterfaceWrapperHelper;
import org.adempiere.service.ClientId;
import org.adempiere.service.ISysConfigBL;
import org.adempiere.test.AdempiereTestHelper;
import org.compiere.model.I_AD_PInstance_Para;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

public class CTSendLookupTest
{
	private static final int CT_CONFIG_ID = 540001;
	private static final int OTHER_CONFIG_ID = 540002;

	private CTSendLookup lookup;

	@BeforeEach
	public void init()
	{
		AdempiereTestHelper.get().init();
		Services.get(ISysConfigBL.class).setValue(CTScriptedExportInvoker.SYSCONFIG_ScriptedExportConfigId, String.valueOf(CT_CONFIG_ID), ClientId.SYSTEM, OrgId.ANY);
		lookup = new CTSendLookup(new CTSendRepository());
	}

	private static void newParam(final int pInstanceId, final String name, final int value)
	{
		final I_AD_PInstance_Para para = InterfaceWrapperHelper.newInstanceOutOfTrx(I_AD_PInstance_Para.class);
		para.setAD_PInstance_ID(pInstanceId);
		para.setParameterName(name);
		para.setP_Number(BigDecimal.valueOf(value));
		InterfaceWrapperHelper.saveRecord(para);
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
		newParam(777, "ChildConfigId", CT_CONFIG_ID);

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
		newParam(666, "ChildConfigId", CT_CONFIG_ID);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(666))).isEmpty();
	}

	/**
	 * Every scripted export puts its source record into {@code Record_ID}; an invocation of another config whose record id
	 * happens to equal a pending {@code CT_Send_ID} must not be taken for a Connect-Transport send.
	 */
	@Test
	public void recordIdOfAnotherScriptedExport_empty()
	{
		final I_CT_Send send = newSend(0);
		newParam(321, "Record_ID", send.getCT_Send_ID());
		newParam(321, "ChildConfigId", OTHER_CONFIG_ID);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(321))).isEmpty();
	}

	@Test
	public void recordIdWithoutConfigParameter_empty()
	{
		final I_CT_Send send = newSend(0);
		newParam(322, "Record_ID", send.getCT_Send_ID());

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(322))).isEmpty();
	}

	@Test
	public void ctConfigNotConfigured_empty()
	{
		Services.get(ISysConfigBL.class).setValue(CTScriptedExportInvoker.SYSCONFIG_ScriptedExportConfigId, "", ClientId.SYSTEM, OrgId.ANY);
		final I_CT_Send send = newSend(0);
		newParam(323, "Record_ID", send.getCT_Send_ID());
		newParam(323, "ChildConfigId", CT_CONFIG_ID);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(323))).isEmpty();
	}

	/**
	 * The config id may also arrive as a text parameter ({@code P_String}, e.g. when the invocation is created via the REST
	 * path); it must still be recognized as the Connect-Transport config.
	 */
	@Test
	public void configIdStoredAsString_matches()
	{
		final I_CT_Send send = newSend(0);
		newParam(324, "Record_ID", send.getCT_Send_ID());

		final I_AD_PInstance_Para configPara = InterfaceWrapperHelper.newInstanceOutOfTrx(I_AD_PInstance_Para.class);
		configPara.setAD_PInstance_ID(324);
		configPara.setParameterName("ChildConfigId");
		configPara.setP_String(String.valueOf(CT_CONFIG_ID));
		InterfaceWrapperHelper.saveRecord(configPara);

		assertThat(lookup.findByPInstanceId(PInstanceId.ofRepoId(324)))
				.get().extracting(I_CT_Send::getCT_Send_ID).isEqualTo(send.getCT_Send_ID());
	}
}
