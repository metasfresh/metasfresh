/*
 * #%L
 * de-metas-common-externalsystem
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

package de.metas.common.externalsystem;

import lombok.experimental.UtilityClass;

@UtilityClass
public class ExternalSystemConstants
{
	public static final String PARAM_API_KEY = "APIKey";
	public static final String PARAM_BASE_PATH = "BasePath";
	public static final String PARAM_TENANT = "Tenant";

	public static final String PARAM_UPDATED_AFTER = "UpdatedAfter";
	public static final String PARAM_UPDATE_AFTER_DOCUMENT = "UpdatedAfterDocument";
	public static final String PARAM_UPDATE_AFTER_ATTACHMENT = "UpdatedAfterAttachment";
	public static final String PARAM_CLIENT_ID = "ClientId";
	public static final String PARAM_CLIENT_SECRET = "ClientSecret";
	public static final String PARAM_CHILD_CONFIG_VALUE = "ChildConfigValue";

	public static final String PARAM_JSON_PATH_CONSTANT_METASFRESH_ID = "JSONPathConstantMetasfreshID";
	public static final String PARAM_JSON_PATH_CONSTANT_SHOPWARE_ID = "JSONPathConstantShopwareID";
	public static final String PARAM_JSON_PATH_CONSTANT_BPARTNER_LOCATION_ID = "JSONPathConstantBPartnerLocationID";
	public static final String PARAM_JSON_PATH_SALES_REP_ID = "JSONPathConstantSalesRepID";
	public static final String PARAM_JSON_PATH_EMAIL = "JSONPathEmail";
	public static final String PARAM_PRODUCT_LOOKUP = "ProductLookup";
	public static final String PARAM_CONFIG_MAPPINGS = "ConfigMappings";
	public static final String PARAM_UOM_MAPPINGS = "UOMMappings";
	public static final String PARAM_JSON_EXPORT_DIRECTORY_SETTINGS = "JsonExportDirectorySettings";

	public static final String PARAM_NORMAL_VAT_RATES = "NormalVAT_Rates";
	public static final String PARAM_FREIGHT_COST_NORMAL_PRODUCT_ID = "M_FreightCost_NormalVAT_Product_ID";

	public static final String PARAM_REDUCED_VAT_RATES = "Reduced_VAT_Rates";
	public static final String PARAM_FREIGHT_COST_REDUCED_PRODUCT_ID = "M_FreightCost_ReducedVAT_Product_ID";

	public static final String PARAM_TARGET_PRICE_LIST_ID = "TargetPriceListId";
	public static final String PARAM_IS_TAX_INCLUDED = "PriceList_IsTaxIncluded";
	public static final String PARAM_PRICE_LIST_CURRENCY_CODE = "PriceListCurrencyCode";

	public static final String PARAM_UPDATED_AFTER_OVERRIDE = "UpdatedAfterOverride";
	public static final String PARAM_ORDER_NO = "OrderNo"; // if set, then this shall override PARAM_UPDATED_AFTER*
	public static final String PARAM_ORDER_ID = "OrderId"; // if set, then this shall override PARAM_UPDATED_AFTER*

	public static final String PARAM_ORDER_PROCESSING = "OrderProcessing";
	public static final String PARAM_ROOT_BPARTNER_ID_FOR_USERS = "RootBPartnerID";

	public static final String PARAM_ALBERTA_ID = "Alberta_Id";
	public static final String PARAM_ALBERTA_ROLE = "Alberta_Role";

	public static final String PARAM_CAMEL_HTTP_RESOURCE_AUTH_KEY = "CamelHttpResourceAuthKey";

	// SFTP Config
	public static final String PARAM_SFTP_HOST_NAME = "SFTP_HostName";
	public static final String PARAM_SFTP_PORT = "SFTP_Port";
	public static final String PARAM_SFTP_USERNAME = "SFTP_Username";
	public static final String PARAM_SFTP_PASSWORD = "SFTP_Password";

	public static final String PARAM_SFTP_PROCESSED_DIRECTORY = "SFTPProcessedDirectory";
	public static final String PARAM_SFTP_ERRORED_DIRECTORY = "SFTPErroredDirectory";
	public static final String PARAM_SFTP_POLLING_FREQUENCY_MS = "SFTPPollingFrequencyInMs";

	public static final String PARAM_SFTP_PRODUCT_TARGET_DIRECTORY = "SFTP_Product_Target_Directory";
	public static final String PARAM_SFTP_PRODUCT_FILE_NAME_PATTERN = "SFTPProductFileNamePattern";

	public static final String PARAM_SFTP_BPARTNER_TARGET_DIRECTORY = "SFTP_BPartner_Target_Directory";
	public static final String PARAM_SFTP_BPARTNER_FILE_NAME_PATTERN = "SFTPBPartnerFileNamePattern";

	public static final String PARAM_SFTP_CREDIT_LIMIT_TARGET_DIRECTORY = "SFTP_CreditLimit_Target_Directory";
	public static final String PARAM_SFTP_CREDIT_LIMIT_FILENAME_PATTERN = "SFTPCreditLimitFileNamePattern";

	public static final String PARAM_SFTP_CONVERSION_RATE_TARGET_DIRECTORY = "SFTP_ConversionRate_Target_Directory";
	public static final String PARAM_SFTP_CONVERSION_RATE_FILENAME_PATTERN = "SFTPConversionRateFileNamePattern";

	public static final String PARAM_SFTP_APPROVED_BY = "SFTP_ApprovedBy";

	// Local File Config
	public static final String PARAM_LOCAL_FILE_PRODUCT_TARGET_DIRECTORY = "LocalFile_Product_Target_Directory";
	public static final String PARAM_LOCAL_FILE_PRODUCT_FILE_NAME_PATTERN = "LocalFileProductFileNamePattern";

	public static final String PARAM_LOCAL_FILE_BPARTNER_FILE_NAME_PATTERN = "LocalFilePartnerFileNamePattern";
	public static final String PARAM_LOCAL_FILE_BPARTNER_TARGET_DIRECTORY = "LocalFile_BPartner_Target_Directory";

	public static final String PARAM_LOCAL_FILE_CREDIT_LIMIT_FILENAME_PATTERN = "LocalFileCreditLimitFileNamePattern";
	public static final String PARAM_LOCAL_FILE_CREDIT_LIMIT_TARGET_DIRECTORY = "LocalFile_CreditLimit_Target_Directory";

	public static final String PARAM_LOCAL_FILE_CONVERSION_RATE_FILENAME_PATTERN = "LocalFileConversionRateFileNamePattern";
	public static final String PARAM_LOCAL_FILE_CONVERSION_RATE_TARGET_DIRECTORY = "LocalFile_ConversionRate_Target_Directory";

	public static final String PARAM_LOCAL_FILE_ROOT_LOCATION = "LocalFileRootLocation";
	public static final String PARAM_LOCAL_FILE_PROCESSED_DIRECTORY = "LocalFileProcessedDirectory";
	public static final String PARAM_LOCAL_FILE_ERRORED_DIRECTORY = "LocalFileErroredDirectory";
	public static final String PARAM_LOCAL_FILE_POLLING_FREQUENCY_MS = "LocalFilePollingFrequencyInMs";

	public static final String PARAM_LOCAL_FILE_APPROVED_BY = "LocalFile_ApprovedBy";
	//

	public static final String QUEUE_NAME_MF_TO_ES = "MF_TO_ExternalSystem";

	/**
	 * Used by apache-camel to request an API-token from metasfresh. See readme for more details. Note that the queue uses the default exchange.
	 */
	public static final String QUEUE_NAME_ES_TO_MF_CUSTOM = "Custom_ExternalSystem_To_Metasfresh";

	/**
	 * Analog to {@link #QUEUE_NAME_ES_TO_MF_CUSTOM}, just for the opposite direction.
	 */
	public static final String QUEUE_NAME_MF_TO_ES_CUSTOM = "Custom_Metasfresh_To_ExternalSystem";


	public static final String PARAM_APP_ID = "AppId";
	public static final String PARAM_CERT_ID = "CertId";
	public static final String PARAM_DEV_ID = "DevId";
	public static final String PARAM_REDIRECT_URL = "RedirectURL";
	public static final String PARAM_API_MODE  = "ApiMode";
	public static final String PARAM_API_USER_REFRESH_TOKEN  = "RefreshToken";

	public static final String PARAM_RABBITMQ_HTTP_URL = "RemoteURL";
	public static final String PARAM_RABBITMQ_HTTP_ROUTING_KEY = "RoutingKey";
	public static final String PARAM_EXTERNAL_SYSTEM_HTTP_URL = "RemoteURL";
	public static final String PARAM_EXTERNAL_SYSTEM_AUTH_TOKEN = "AuthToken";
	public static final String PARAM_BPARTNER_ID = "BPartnerId";
	public static final String PARAM_HU_ID = "HUId";
	public static final String PARAM_TENANT_ID = "TenantId";
	public static final String PARAM_RABBIT_MQ_AUTH_TOKEN = "RabbitMQAuthToken";
	public static final String PARAM_JSON_EXTERNAL_REFERENCE_LOOKUP_REQUEST = "JsonExternalReferenceLookupRequest";

	public static final String PARAM_PP_ORDER_ID = "PP_Order_ID";
	public static final String PARAM_PLU_FILE_TEMPLATE_BASE_FOLDER_NAME = "PluTemplateFile_BaseFolderName";
	public static final String PARAM_PLU_FILE_DESTINATION = "PluFileDestination";
	public static final String PARAM_TCP_PORT_NUMBER = "TCP_PortNumber";
	public static final String PARAM_TCP_HOST = "TCP_Host";
	public static final String PARAM_PLU_FILE_SERVER_FOLDER = "PluFileLocalServerFolder";
	public static final String PARAM_PLU_FILE_CONFIG = "PluFileConfig";
	public static final String PARAM_PLU_FILE_EXPORT_AUDIT_ENABLED = "PluFileExportAuditEnabled";
	public static final String PARAM_CUSTOM_QUERY_AD_PROCESS_VALUE = "CustomQueryAdProcessValue";
	
	public static final String HEADER_PINSTANCE_ID = "x-adpinstanceid";
	public static final String HEADER_EXTERNALSYSTEM_CONFIG_ID = "x-externalsystemconfigid";
	public static final String PARAM_JSON_AVAILABLE_FOR_SALES = "JsonAvailableForSales";

	public static final int DEFAULT_SW6_ORDER_PAGE_SIZE = 100;

	public static final String API_REQUEST_AUDIT_TABLE_NAME = "API_Request_Audit";

	public static final String PARAM_JSON_AVAILABLE_STOCK = "JsonAvailableStock";

	public static final String PARAM_FEEDBACK_RESOURCE_URL = "FeedbackResourceURL";
	public static final String PARAM_FEEDBACK_RESOURCE_AUTH_TOKEN = "FeedbackResourceAuthToken";

	public static final String PARAM_PRODUCT_TYPE_MAPPINGS = "ProductTypeMappings";
	public static final String PARAM_PRODUCT_CATEGORY_MAPPINGS = "ProductCategoryMappings";
	public static final String PARAM_CHECK_DESCRIPTION_FOR_MATERIAL_TYPE = "CheckDescriptionForMaterialType";

	public static final String PARAM_PROJECT_ID = "C_Project_ID";

	public static final String PARAM_PostGREST_AD_Process_Value = "PostgREST_AD_Process_Value";

	public static final String PARAM_PostGREST_JSONParamList = "PostgREST_Invoke_AD_Process_JSONParamList";

	public static final String PARAM_SAP_SignedVersion = "SAP_SignedVersion";
	public static final String PARAM_SAP_SignedPermissions = "SAP_SignedPermissions";
	public static final String PARAM_SAP_Signature = "SAP_Signature";
	public static final String PARAM_SAP_Post_Acct_Documents_Path = "SAP_Post_Acct_Documents_Path";
	public static final String PARAM_SAP_ApiVersion = "SAP_ApiVersion";

	public static final String PARAM_SAP_BPARTNER_IMPORT_SETTINGS = "SAP_BPartner_Import_Settings";

	public static final String PARAM_TARGET_DIRECTORY = "TargetDirectory";
	public static final String PARAM_PRINTING_QUEUE_ID = "PrintingQueueId";

	public static final String PARAM_LOCAL_FILE_WAREHOUSE_FILE_NAME_PATTERN = "LocalFileWarehouseFileNamePattern";

	public static final String PARAM_LOCAL_FILE_PURCHASE_ORDER_FILE_NAME_PATTERN = "LocalFilePurchaseOrderFileNamePattern";

	public static final String PARAM_TAX_CATEGORY_MAPPINGS = "TaxCategoryMappings";

	public static final String PARAM_SCRIPTEDADAPTER_FROM_MF_METASFRESH_INPUT = "messageFromMetasfresh";
	public static final String PARAM_SCRIPTEDADAPTER_JAVASCRIPT_IDENTIFIER = "scriptIdentifier";
	public static final String PARAM_SCRIPTEDADAPTER_OUTBOUND_ENDPOINT_PARAMETERS = "outboundEndpointData";
	public static final String PARAM_SCRIPTEDADAPTER_FROM_MF_HTTP_EP = "outboundHttpEP";
	public static final String PARAM_SCRIPTEDADAPTER_FROM_MF_HTTP_TOKEN = "outboundHttpToken";
	public static final String PARAM_SCRIPTEDADAPTER_FROM_MF_HTTP_METHOD = "outboundHttpMethod";
	public static final String PARAM_SCRIPTEDADAPTER_OUTBOUND_RECORD_TABLE_NAME = "outboundRecordTableName";
	public static final String PARAM_SCRIPTEDADAPTER_OUTBOUND_RECORD_ID = "outboundRecordId";
	public static final String PARAM_SCRIPTEDADAPTER_OUTBOUND_DOCUMENT_NO = "outboundDocumentNo";
	public static final String PARAM_ERROR_CONTEXT = "errorContext";
	public static final String COMMAND_CONVERT_MESSAGE_FROM_METASFRESH = "ConvertMsgFromMF";

	public static final String PARAM_SCRIPTEDADAPTER_TO_MF_ENDPOINT_NAME = "endpointName";
	public static final String PARAM_SCRIPTEDADAPTER_TO_MF_SCRIPT_IDENTIFIER = "scriptIdentifier";
	public static final String PARAM_SCRIPTEDADAPTER_TO_MF_TOKEN = "token";
	/**
	 * Stable per-child identity used as the dynamic SFTP poll-route id (and the ssh-key temp-file map key).
	 * Keyed on the child config id — NOT on the endpoint {@code Value} — so that changing the child's
	 * endpoint (different endpoint record / changed host) does not orphan the previously-started route:
	 * Stop/disable recomputes the SAME key and tears the running poller down. See
	 * {@code ScriptedImportConversionSftpRouteBuilder}.
	 */
	public static final String PARAM_SCRIPTEDADAPTER_TO_MF_ROUTE_KEY = "scriptedImportRouteKey";

	// SFTP polling parameters (for ScriptedImportConversion inbound polling)
	public static final String PARAM_SFTP_POLLING_ENDPOINT_HOST = "sftpHost";
	public static final String PARAM_SFTP_POLLING_ENDPOINT_PORT = "sftpPort";
	public static final String PARAM_SFTP_POLLING_ENDPOINT_USERNAME = "sftpUsername";
	public static final String PARAM_SFTP_POLLING_ENDPOINT_PASSWORD = "sftpPassword";
	public static final String PARAM_SFTP_POLLING_ENDPOINT_PRIVATE_KEY = "sshPrivateKey";
	public static final String PARAM_SFTP_POLLING_ENDPOINT_AUTH_TYPE = "sftpAuthType";
	public static final String PARAM_SFTP_POLLING_ENDPOINT_REMOTE_PATH = "sftpRemotePath";
	public static final String PARAM_SFTP_POLLING_INTERVAL_MS = "sftpPollingIntervalMs";

	// LOCAL_FILE polling parameters (for ScriptedImportConversion inbound polling)
	public static final String PARAM_LOCAL_FILE_POLLING_ENDPOINT_ROOT_LOCATION = "localRootLocation";
	public static final String PARAM_LOCAL_FILE_POLLING_ENDPOINT_FILE_NAME_PATTERN = "importFileNamePattern";
	public static final String PARAM_LOCAL_FILE_POLLING_ENDPOINT_FREQUENCY_MS = "frequency";

	// Local, transport-agnostic archive folders (used by the SFTP, LOCAL_FILE, and REST import flows).
	public static final String PARAM_PROCESSED_DIR = "processedDirectory";
	public static final String PARAM_ERROR_DIR = "errorDirectory";

	/**
	 * The import script of the Connect-Transport feedback files. A scripted-import child with an SFTP endpoint and this script is polled by
	 * the Connect-Transport feedback route (one login for the CSV/, PDF/ and ZIP/ subfolders of the endpoint's remote path), not by the
	 * generic SFTP route.
	 */
	public static final String SCRIPTEDADAPTER_CONNECT_TRANSPORT_FEEDBACK_SCRIPT_IDENTIFIER = "ct2m_events";

	// Shared SFTP auth type values (used by both backend enum and Camel routes)
	public static final String SFTP_AUTH_TYPE_PASSWORD = "PASSWORD";
	public static final String SFTP_AUTH_TYPE_SSH_KEY = "SSH_KEY";
}

