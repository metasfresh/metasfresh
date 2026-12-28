/*
 * #%L
 * de.metas.externalsystem
 * %%
 * Copyright (C) 2025 metas GmbH
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as
 * published by the Free Software Foundation, either version 2 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public
 * License along with this program. If not, see
 * <http://www.gnu.org/licenses/gpl-2.0.html>.
 * #L%
 */

package de.metas.externalsystem.endpoint;

import com.google.common.annotations.VisibleForTesting;
import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import de.metas.externalsystem.endpoint.ExternalSystemEndpointRepository.ColumnValue;
import de.metas.externalsystem.model.I_ExternalSystem_Endpoint;
import de.metas.common.util.StringUtils;
import de.metas.i18n.AdMessageKey;
import de.metas.util.Check;
import de.metas.util.Services;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.adempiere.ad.expression.api.IExpressionEvaluator.OnVariableNotFound;
import org.adempiere.ad.expression.api.IExpressionFactory;
import org.adempiere.ad.expression.api.ILogicExpression;
import org.adempiere.exceptions.AdempiereException;
import org.adempiere.model.InterfaceWrapperHelper;
import org.compiere.util.Evaluatee;
import org.compiere.util.Evaluatees;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Resets every endpoint field the window no longer shows to the value a newly created record would carry:
 * whenever the transport type or one of the two authentication types changes, each field the resulting
 * configuration HIDES is set back to its {@code AD_Column.DefaultValue}, or to no value where the column
 * carries none. {@code AD_Column.DefaultValue} itself fires on record creation only, which is why this
 * service has to apply it.
 * <p>
 * <b>Scope: only columns whose {@code AD_Field} is active.</b> A column no configuration renders is hidden
 * by none either, and resetting it would destroy a value with no field left to restore it from.
 * {@code Type} is the case in point: its field is inactive, and its {@code AD_Column.MandatoryLogic} is
 * {@code @TransportType/X@='HTTP'} -- so clearing it would leave every HTTP endpoint unsaveable.
 * <p>
 * <b>Assumption: a save never arrives with a half-configured transport</b> -- {@code TransportType=SFTP}
 * with {@code SftpAuthType} still unset would read as "not password authentication" and take the password
 * away. The SFTP columns' {@code AD_Column.MandatoryLogic} rules that out for a WINDOW save, but
 * {@link de.metas.externalsystem.endpoint.interceptor.ExternalSystem_Endpoint} fires on every
 * {@code save()}: a writer outside a window is not covered.
 */
@Service
@RequiredArgsConstructor
public class ExternalSystemEndpointService
{
	/**
	 * The columns whose values decide what the window shows, and exactly the columns
	 * {@link #resetFieldsHiddenByTheNewConfiguration(I_ExternalSystem_Endpoint)} is triggered on: a
	 * {@link HideableColumn#getDisplayLogic() display logic} referencing a fourth column would not be
	 * re-evaluated when that column changed. {@code ExternalSystemEndpointServiceTest.VisibilityRules} pins
	 * this.
	 */
	@VisibleForTesting
	static final ImmutableSet<String> VISIBILITY_GOVERNING_COLUMN_NAMES = ImmutableSet.of(
			I_ExternalSystem_Endpoint.COLUMNNAME_TransportType,
			I_ExternalSystem_Endpoint.COLUMNNAME_AuthType,
			I_ExternalSystem_Endpoint.COLUMNNAME_SftpAuthType);

	@NonNull private final IExpressionFactory expressionFactory = Services.get(IExpressionFactory.class);

	@NonNull private final ExternalSystemEndpointRepository endpointRepository;

	/**
	 * Every column this endpoint's window can hide, with the condition it is shown under and the value being
	 * hidden leaves behind. Each {@code displayLogic} is a <b>verbatim copy</b> of that field's
	 * {@code AD_Field.DisplayLogic} and each {@link #hideableWithColumnDefault} value of that column's
	 * {@code AD_Column.DefaultValue}, so a migration script changing either must change the copy here;
	 * {@code externalSystemEndpointDisplayLogic.feature} holds both against the live dictionary. A column
	 * with no display logic is always visible and does not belong here (e.g. {@code Value}).
	 * <p>
	 * Lazily built: compiling a logic expression asks a sysconfig, not necessarily answerable while this
	 * bean is being constructed.
	 */
	@VisibleForTesting
	final Supplier<ImmutableList<HideableColumn>> hideableColumns = Suppliers.memoize(this::createHideableColumns);

	private static final String VISIBLE_FOR_HTTP = "@TransportType/X@='HTTP'";
	private static final String VISIBLE_FOR_SFTP = "@TransportType/X@='SFTP'";
	private static final String VISIBLE_FOR_LOCAL_FILE = "@TransportType/X@='LOCAL_FILE'";
	private static final String VISIBLE_FOR_HTTP_FORM_TOKEN = "@TransportType/X@='HTTP' & @AuthType/X@='FormToken'";
	/** The FormToken upload builds its own multipart body, so the generic file-upload flag is not offered for it. */
	private static final String VISIBLE_FOR_HTTP_EXCEPT_FORM_TOKEN = "@TransportType/X@='HTTP' & @AuthType/X@!'FormToken'";
	/** One FormToken upload is one file, so array fan-out is not offered for it; every other configuration keeps it. */
	private static final String VISIBLE_EXCEPT_FOR_HTTP_FORM_TOKEN = "@TransportType/X@!'HTTP' | @AuthType/X@!'FormToken'";
	private static final String VISIBLE_FOR_HTTP_OAUTH2 = "@TransportType/X@='HTTP' & @AuthType/X@='OAuth2'";

	/** parameter {0}: the charset name as saved */
	@VisibleForTesting
	static final AdMessageKey MSG_UNKNOWN_HTTP_CHARSET = AdMessageKey.of("de.metas.externalsystem.endpoint.ExternalSystemEndpointService.UnknownHttpCharset");

	/** verbatim copy of {@code ExternalSystem_Endpoint.TransportType}'s {@code AD_Column.DefaultValue} (and database default) */
	private static final TransportType TRANSPORT_TYPE_COLUMN_DEFAULT = TransportType.HTTP;

	/** verbatim copy of {@code ExternalSystem_Endpoint.ContentType}'s {@code AD_Column.DefaultValue}: the content type of a JSON request body */
	private static final String CONTENT_TYPE_COLUMN_DEFAULT = "application/json";

	private ImmutableList<HideableColumn> createHideableColumns()
	{
		return ImmutableList.of(
				// HTTP transport
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_HttpEndPoint, VISIBLE_FOR_HTTP),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_OutboundHttpMethod, VISIBLE_FOR_HTTP),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_FormTokenReadTimeoutSec, VISIBLE_FOR_HTTP_FORM_TOKEN),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_HttpFilenamePattern, VISIBLE_FOR_HTTP_FORM_TOKEN),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_HttpCharset, VISIBLE_FOR_HTTP_FORM_TOKEN),
				hideableWithColumnDefault(I_ExternalSystem_Endpoint.COLUMNNAME_ContentType, VISIBLE_FOR_HTTP,
						CONTENT_TYPE_COLUMN_DEFAULT),
				hideableWithColumnDefault(I_ExternalSystem_Endpoint.COLUMNNAME_IsFileUpload, VISIBLE_FOR_HTTP_EXCEPT_FORM_TOKEN,
						false),
				hideableWithColumnDefault(I_ExternalSystem_Endpoint.COLUMNNAME_IsArrayFanOut, VISIBLE_EXCEPT_FOR_HTTP_FORM_TOKEN,
						false),
				// HTTP authentication
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_AuthType, VISIBLE_FOR_HTTP),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_AuthToken,
						"@TransportType/X@='HTTP' & (@AuthType/X@='Token' | @AuthType/X@='FormToken')"),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_LoginUsername,
						"@TransportType/X@='HTTP' & (@AuthType/X@='OAuth' | @AuthType/X@='Basic' | @AuthType/X@='OAuth2')"),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_Password,
						"(@TransportType/X@='HTTP' & @AuthType/X@='Basic') | (@TransportType/X@='SFTP' & @SftpAuthType/X@='PASSWORD') | (@TransportType/X@='HTTP' & @AuthType/X@='OAuth2') | (@TransportType/X@='HTTP' & @AuthType/X@='OAuth')"),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_ClientId,
						"@TransportType/X@='HTTP' & (@AuthType/X@='OAuth' | @AuthType/X@='OAuth2')"),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_ClientSecret,
						"@TransportType/X@='HTTP' & (@AuthType/X@='OAuth' | @AuthType/X@='OAuth2')"),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SasSignature,
						"@TransportType/X@='HTTP' & @AuthType/X@='SAS'"),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_OAuthTokenUrl, VISIBLE_FOR_HTTP_OAUTH2),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_OAuthScope, VISIBLE_FOR_HTTP_OAUTH2),
				// SFTP transport
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SftpHost, VISIBLE_FOR_SFTP),
				hideableWithColumnDefault(I_ExternalSystem_Endpoint.COLUMNNAME_SftpPort, VISIBLE_FOR_SFTP,
						22),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SftpUsername, VISIBLE_FOR_SFTP),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SftpRemotePath, VISIBLE_FOR_SFTP),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SftpFilenamePattern, VISIBLE_FOR_SFTP),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SftpCharset, VISIBLE_FOR_SFTP),
				hideableWithColumnDefault(I_ExternalSystem_Endpoint.COLUMNNAME_SftpPollingIntervalMs, VISIBLE_FOR_SFTP,
						60_000),
				// SFTP authentication
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SftpAuthType, VISIBLE_FOR_SFTP),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_SshPrivateKey,
						"@TransportType/X@='SFTP' & @SftpAuthType/X@='SSH_KEY'"),
				// LOCAL_FILE transport
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_LocalRootLocation, VISIBLE_FOR_LOCAL_FILE),
				hideableWithColumnDefault(I_ExternalSystem_Endpoint.COLUMNNAME_Frequency, VISIBLE_FOR_LOCAL_FILE,
						60_000),
				hideable(I_ExternalSystem_Endpoint.COLUMNNAME_ImportFileNamePattern, VISIBLE_FOR_LOCAL_FILE));
	}

	/** A column with no {@code AD_Column.DefaultValue}: hiding it leaves it with no value. */
	private HideableColumn hideable(
			@NonNull final String columnName,
			@NonNull final String displayLogic)
	{
		return new HideableColumn(columnName, displayLogic, compile(displayLogic), null);
	}

	/**
	 * A column that carries an {@code AD_Column.DefaultValue}: hiding it puts that value back.
	 * {@code columnDefault} is the dictionary's value in the type the column stores -- {@code 22}, not
	 * {@code "22"}, and {@code false} for {@code 'N'}.
	 */
	private HideableColumn hideableWithColumnDefault(
			@NonNull final String columnName,
			@NonNull final String displayLogic,
			@NonNull final Object columnDefault)
	{
		return new HideableColumn(columnName, displayLogic, compile(displayLogic), columnDefault);
	}

	private ILogicExpression compile(@NonNull final String displayLogic)
	{
		return expressionFactory.compile(displayLogic, ILogicExpression.class);
	}

	/**
	 * The {@code AD_Field.DisplayLogic} copy this class carries, per column it can hide. Public for
	 * {@code externalSystemEndpointDisplayLogic.feature} -- the only test home that runs against a database
	 * with the migration scripts applied.
	 */
	@VisibleForTesting
	public ImmutableMap<String, String> getDisplayLogicByColumnName()
	{
		return hideableColumns.get().stream()
				.collect(ImmutableMap.toImmutableMap(HideableColumn::getColumnName, HideableColumn::getDisplayLogic));
	}

	/**
	 * The {@code AD_Column.DefaultValue} copy this class carries; an absent column is claimed to have no
	 * default, which the same reader as {@link #getDisplayLogicByColumnName()} checks.
	 */
	@VisibleForTesting
	public ImmutableMap<String, Object> getColumnDefaultByColumnName()
	{
		return hideableColumns.get().stream()
				.filter(column -> column.getValueWhenHidden() != null)
				.collect(ImmutableMap.toImmutableMap(HideableColumn::getColumnName, HideableColumn::getValueWhenHidden));
	}

	/**
	 * For a new endpoint:
	 * <ul>
	 * <li>HTTP with authentication type {@code FormToken}: like {@link #resetFieldsHiddenByTheNewConfiguration}: a ticked file upload or array
	 * fan-out is unticked, and its content type starts empty instead of at the column default (a content type of its own stays);</li>
	 * <li>HTTP with another authentication type and no content type: gets the column default {@value #CONTENT_TYPE_COLUMN_DEFAULT}, which it
	 * requires. The column has no database default (an empty content type of a new {@code FormToken} endpoint must stay empty), so a writer
	 * outside the window that sets none gets it here;</li>
	 * <li>any other endpoint is left as it is.</li>
	 * </ul>
	 * A new endpoint without transport type gets the column default {@code HTTP} first, which the database would store anyway (e.g. the
	 * scripted export setup creates its endpoints so).
	 */
	public void resetFieldsOfNewEndpoint(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		if (Check.isBlank(endpoint.getTransportType()))
		{
			// the database stores its default anyway; set it here so that the rules below see the transport the record gets
			endpoint.setTransportType(TRANSPORT_TYPE_COLUMN_DEFAULT.getCode());
		}

		if (TransportType.ofNullableCode(endpoint.getTransportType()) != TransportType.HTTP)
		{
			return;
		}

		if (EndpointAuthType.ofNullableCode(endpoint.getAuthType()) == EndpointAuthType.FormToken)
		{
			resetFieldsHiddenByTheNewConfiguration(endpoint);
		}
		else
		{
			contentTypeOfTheNewConfiguration(endpoint)
					.ifPresent(contentType -> endpointRepository.setColumnValues(endpoint, ImmutableList.of(contentType)));
		}
	}

	/**
	 * For the window, when the transport or authentication type is chosen, so that the content type follows at once and not only on the next
	 * save ({@link #contentTypeOfTheNewConfiguration} stays the rule of every save):
	 * <ul>
	 * <li>a switch to HTTP with authentication type {@code FormToken} (a new endpoint, or a saved one that was not stored so) empties the
	 * content type, whatever it holds: the user picks the content type of the file afterwards. This is stricter than the save, which keeps a
	 * content type other than the default set in the same save;</li>
	 * <li>an endpoint stored as HTTP + {@code FormToken} keeps its stored content type when another transport or authentication type and
	 * then HTTP + {@code FormToken} again is chosen before saving: that is no switch, and the save would keep it too. Only the default
	 * {@value #CONTENT_TYPE_COLUMN_DEFAULT} that this window filled in meanwhile (it differs from the stored value) is emptied: the save
	 * would not, as none of the governing columns changed. A content type other than the default picked meanwhile is a choice for the file
	 * and stays;</li>
	 * <li>HTTP with another authentication type and no content type (it left {@code FormToken}): gets the content type the endpoint is stored
	 * with back, which it requires -- or, for a new endpoint or one stored without, the column default {@value #CONTENT_TYPE_COLUMN_DEFAULT}.
	 * The column default would replace a stored content type unasked: once the authentication type is the stored one again, the save does
	 * not correct it, as none of the governing columns changed;</li>
	 * <li>any other transport hides the field and is left to the save.</li>
	 * </ul>
	 */
	public void updateContentTypeOfTheChosenConfiguration(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		if (TransportType.ofNullableCode(endpoint.getTransportType()) != TransportType.HTTP)
		{
			return;
		}

		if (EndpointAuthType.ofNullableCode(endpoint.getAuthType()) == EndpointAuthType.FormToken)
		{
			// the default differing from the stored value was filled in by this window while another authentication type was chosen
			final boolean isDefaultFilledInMeanwhile = CONTENT_TYPE_COLUMN_DEFAULT.equals(endpoint.getContentType())
					&& InterfaceWrapperHelper.isValueChanged(endpoint, I_ExternalSystem_Endpoint.COLUMNNAME_ContentType);
			if (isSwitchToFormToken(endpoint) || isDefaultFilledInMeanwhile)
			{
				endpoint.setContentType(null);
			}
		}
		else if (Check.isBlank(endpoint.getContentType()))
		{
			final String storedContentType = InterfaceWrapperHelper.isNew(endpoint)
					? null
					: endpointRepository.getStoredContentType(ExternalSystemEndpointId.ofRepoId(endpoint.getExternalSystem_Endpoint_ID()));
			endpoint.setContentType(Check.isBlank(storedContentType) ? CONTENT_TYPE_COLUMN_DEFAULT : storedContentType);
		}
	}

	/** For an endpoint that is HTTP + {@code FormToken} now: true if it is new or was stored with another transport or authentication type. */
	private static boolean isSwitchToFormToken(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		return InterfaceWrapperHelper.isNew(endpoint)
				|| InterfaceWrapperHelper.isValueChanged(endpoint, I_ExternalSystem_Endpoint.COLUMNNAME_AuthType, I_ExternalSystem_Endpoint.COLUMNNAME_TransportType);
	}

	/** Puts every field the endpoint's new configuration hides back to its column default. */
	public void resetFieldsHiddenByTheNewConfiguration(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		assertTransportTypeIsAKnownCode(endpoint);

		// ONE snapshot of the state the record is about to be stored in decides every field: clearing e.g.
		// AuthType must not change the verdict already reached for Password
		final Evaluatee newConfiguration = extractVisibilityGoverningValues(endpoint);

		final ImmutableList.Builder<ColumnValue> columnValues = ImmutableList.builder();
		hideableColumns.get().stream()
				.filter(column -> !column.isVisible(newConfiguration))
				.map(column -> ColumnValue.of(column.getColumnName(), column.getValueWhenHidden()))
				.forEach(columnValues::add);
		contentTypeOfTheNewConfiguration(endpoint).ifPresent(columnValues::add);

		endpointRepository.setColumnValues(endpoint, columnValues.build());
	}

	/**
	 * {@code ContentType} is shown for every HTTP endpoint, but means two things: the content type of the request body, whose default is
	 * {@value #CONTENT_TYPE_COLUMN_DEFAULT} and which every authentication type but {@code FormToken} requires; and, under {@code FormToken},
	 * the content type of the uploaded file, which may be empty (the upload then sends its default). So:
	 * <ul>
	 * <li>a switch to {@code FormToken}, or a new {@code FormToken} endpoint, empties a content type nobody chose for the file: the column
	 * default, or a value the record had before this save -- the content type of a request body is no content type of the file. A content
	 * type other than the default that is set in the same save (or on creation) is a choice for the file and stays, and so does one other
	 * than the default that was set while the endpoint already was {@code FormToken} (a change of another governing column is no switch);</li>
	 * <li>an HTTP endpoint of any other authentication type that has none (it left {@code FormToken} empty) gets the column default back.</li>
	 * </ul>
	 * Another transport hides the field, which {@link #hideableColumns} covers.
	 */
	@NonNull
	private static Optional<ColumnValue> contentTypeOfTheNewConfiguration(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		if (TransportType.ofNullableCode(endpoint.getTransportType()) != TransportType.HTTP)
		{
			return Optional.empty();
		}

		final String contentType = endpoint.getContentType();
		if (EndpointAuthType.ofNullableCode(endpoint.getAuthType()) == EndpointAuthType.FormToken)
		{
			final boolean isNew = InterfaceWrapperHelper.isNew(endpoint);
			final boolean isSwitchToFormToken = isSwitchToFormToken(endpoint);
			final boolean isChosenForTheFile = !Check.isBlank(contentType)
					&& !CONTENT_TYPE_COLUMN_DEFAULT.equals(contentType)
					&& (isNew || !isSwitchToFormToken || InterfaceWrapperHelper.isValueChanged(endpoint, I_ExternalSystem_Endpoint.COLUMNNAME_ContentType));
			return isChosenForTheFile || Check.isBlank(contentType)
					? Optional.empty()
					: Optional.of(ColumnValue.of(I_ExternalSystem_Endpoint.COLUMNNAME_ContentType, null));
		}
		if (Check.isBlank(contentType))
		{
			return Optional.of(ColumnValue.of(I_ExternalSystem_Endpoint.COLUMNNAME_ContentType, CONTENT_TYPE_COLUMN_DEFAULT));
		}
		return Optional.empty();
	}

	/**
	 * Refuses an {@code HttpCharset} this system knows no charset for, or only one that cannot write: the FormToken upload writes its file
	 * in that charset, so every send would fail on it. Read as the upload reads it -- trimmed, empty meaning its default UTF-8.
	 */
	public void assertHttpCharsetIsKnown(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		final String charsetName = StringUtils.trimBlankToNull(endpoint.getHttpCharset());
		if (charsetName == null)
		{
			return;
		}

		if (!isCharsetThatCanEncode(charsetName))
		{
			throw new AdempiereException(MSG_UNKNOWN_HTTP_CHARSET, charsetName).markAsUserValidationError();
		}
	}

	/** a decode-only charset (e.g. the JDK's x-JISAutoDetect) cannot write the file, so it is no upload charset either */
	private static boolean isCharsetThatCanEncode(@NonNull final String charsetName)
	{
		try
		{
			return Charset.forName(charsetName).canEncode();
		}
		catch (final IllegalArgumentException e) // IllegalCharsetNameException or UnsupportedCharsetException
		{
			return false;
		}
	}

	/**
	 * Refuses a transport code {@link TransportType} has no constant for -- no condition in
	 * {@link #createHideableColumns()} is keyed on it, so the reset would hit EVERY hideable column in a
	 * single save. No new restriction: {@code ExternalSystemEndpointRepository#fromRecord} resolves the very
	 * same {@link TransportType#ofCode(String)}, so such a record would be unloadable anyway. A known code
	 * with no rule keyed on it passes here; that is
	 * {@code ExternalSystemEndpointServiceTest.VisibilityRules}' separate guarantee.
	 */
	private static void assertTransportTypeIsAKnownCode(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		final String transportTypeCode = Check.assumeNotEmpty(
				endpoint.getTransportType(),
				"TransportType must be set on {} -- it is a mandatory column",
				I_ExternalSystem_Endpoint.Table_Name);

		TransportType.ofCode(transportTypeCode);
	}

	/**
	 * The record's {@link #VISIBILITY_GOVERNING_COLUMN_NAMES} values, as the display logic expressions read
	 * them. A column that holds no value is left out, so the expression falls back to its own default "X" --
	 * which no rule compares against (see {@link HideableColumn#isVisible}).
	 */
	private static Evaluatee extractVisibilityGoverningValues(@NonNull final I_ExternalSystem_Endpoint endpoint)
	{
		final Map<String, String> values = new HashMap<>();
		putIfNotNull(values, I_ExternalSystem_Endpoint.COLUMNNAME_TransportType, endpoint.getTransportType());
		putIfNotNull(values, I_ExternalSystem_Endpoint.COLUMNNAME_AuthType, endpoint.getAuthType());
		putIfNotNull(values, I_ExternalSystem_Endpoint.COLUMNNAME_SftpAuthType, endpoint.getSftpAuthType());
		return Evaluatees.ofMap(values);
	}

	private static void putIfNotNull(
			@NonNull final Map<String, String> values,
			@NonNull final String columnName,
			@Nullable final String value)
	{
		if (value != null)
		{
			values.put(columnName, value);
		}
	}

	/** A column the window hides under some configurations, and what "hidden" must leave behind. */
	@Value
	@VisibleForTesting
	static class HideableColumn
	{
		@NonNull String columnName;

		/** verbatim copy of this column's field's {@code AD_Field.DisplayLogic} */
		@NonNull String displayLogic;

		@NonNull ILogicExpression visibleIf;

		/**
		 * verbatim copy of this column's {@code AD_Column.DefaultValue}, in the type the column stores;
		 * {@code null} where the dictionary gives the column no default -- hiding then takes the value away
		 */
		@Nullable Object valueWhenHidden;

		boolean isVisible(@NonNull final Evaluatee configuration)
		{
			// Agrees with the window only while every rule stays inside the three governing columns and
			// compares against a literal that is neither empty nor the variable's own CtxName default: on a
			// ROOT tab an unset ref-list field reads as "" in the window, while here the column is simply
			// absent, so the default "X" wins. Pinned by ExternalSystemEndpointServiceTest.VisibilityRules.
			final Boolean visible = visibleIf.evaluate(configuration, OnVariableNotFound.ReturnNoResult);
			return Boolean.TRUE.equals(visible);
		}
	}
}
