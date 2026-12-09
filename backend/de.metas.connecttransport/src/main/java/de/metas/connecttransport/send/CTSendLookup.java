package de.metas.connecttransport.send;

import de.metas.connecttransport.model.I_CT_Send;
import de.metas.externalsystem.scriptedexportconversion.ExternalSystemScriptedExportConversionConfigId;
import de.metas.process.IADPInstanceDAO;
import de.metas.process.PInstanceId;
import de.metas.process.ProcessInfoParameter;
import de.metas.util.Services;
import lombok.NonNull;
import org.adempiere.ad.dao.IQueryBL;
import org.adempiere.service.ISysConfigBL;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

import static de.metas.externalsystem.process.InvokeExternalSystemProcess.PARAM_CHILD_CONFIG_ID;

/**
 * Finds the {@code CT_Send} behind an external-system invocation callback.
 * <p>
 * First by {@code CT_Send.AD_PInstance_ID}; when the callback beat that write, by the {@code Record_ID} parameter of the
 * invocation's {@code AD_PInstance} (saved before the invocation is sent and stored as a number, hence the number-tolerant read).
 * Every scripted export writes its source record into {@code Record_ID}, so that fallback applies only when the invocation's
 * {@code ChildConfigId} parameter is the Connect-Transport config (sysconfig {@value CTScriptedExportInvoker#SYSCONFIG_ScriptedExportConfigId});
 * otherwise another export's callback would be taken for the {@code CT_Send} that happens to have the same id.
 * <p>
 * Fail-closed by design: if that sysconfig is changed between a send and its callback, the {@code Record_ID} fallback no longer
 * matches and the callback finds no {@code CT_Send}; the primary match by {@code CT_Send.AD_PInstance_ID} still works.
 */
@Component
public class CTSendLookup
{
	private static final String PARAM_Record_ID = "Record_ID";

	private final IQueryBL queryBL = Services.get(IQueryBL.class);
	private final IADPInstanceDAO pInstanceDAO = Services.get(IADPInstanceDAO.class);
	@NonNull private final ISysConfigBL sysConfigBL = Services.get(ISysConfigBL.class);

	@NonNull
	public Optional<I_CT_Send> findByPInstanceId(@NonNull final PInstanceId pInstanceId)
	{
		final I_CT_Send byColumn = queryBL.createQueryBuilder(I_CT_Send.class)
				.addEqualsFilter(I_CT_Send.COLUMNNAME_AD_PInstance_ID, pInstanceId)
				.orderBy(I_CT_Send.COLUMNNAME_CT_Send_ID)
				.create()
				.first(I_CT_Send.class);
		if (byColumn != null)
		{
			return Optional.of(byColumn);
		}

		final List<ProcessInfoParameter> params = pInstanceDAO.retrieveProcessInfoParameters(pInstanceId);
		if (!isConnectTransportInvocation(params))
		{
			return Optional.empty();
		}

		return getIntParameter(params, PARAM_Record_ID)
				.map(ctSendId -> queryBL.createQueryBuilder(I_CT_Send.class)
						.addEqualsFilter(I_CT_Send.COLUMNNAME_CT_Send_ID, ctSendId)
						.create()
						.first(I_CT_Send.class));
	}

	private boolean isConnectTransportInvocation(@NonNull final List<ProcessInfoParameter> params)
	{
		final Optional<ExternalSystemScriptedExportConversionConfigId> ctConfigId = CTScriptedExportInvoker.getConfiguredConfigId(sysConfigBL);
		final Optional<Integer> invocationConfigId = getIntParameter(params, PARAM_CHILD_CONFIG_ID);
		return ctConfigId.isPresent()
				&& invocationConfigId.isPresent()
				&& invocationConfigId.get() == ctConfigId.get().getRepoId();
	}

	@NonNull
	private static Optional<Integer> getIntParameter(@NonNull final List<ProcessInfoParameter> params, @NonNull final String name)
	{
		return params.stream()
				.filter(param -> name.equals(param.getParameterName()))
				.map(ProcessInfoParameter::getParameterAsInt)
				.filter(value -> value > 0)
				.findFirst();
	}
}
