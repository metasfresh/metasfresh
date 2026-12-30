package de.metas.connecttransport.model;

import javax.annotation.Nullable;
import org.adempiere.model.ModelColumn;

/** Generated Interface for CT_PendingResult
 *  @author metasfresh (generated) 
 */
@SuppressWarnings("unused")
public interface I_CT_PendingResult 
{

	String Table_Name = "CT_PendingResult";

//	/** AD_Table_ID=542667 */
//	int Table_ID = org.compiere.model.MTable.getTable_ID(Table_Name);


	/**
	 * Get Client.
	 * Client/Tenant for this installation.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Client_ID();

	String COLUMNNAME_AD_Client_ID = "AD_Client_ID";

	/**
	 * Set Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setAD_Org_ID (int AD_Org_ID);

	/**
	 * Get Organisation.
	 * Organisational entity within client
	 *
	 * <br>Type: Search
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getAD_Org_ID();

	String COLUMNNAME_AD_Org_ID = "AD_Org_ID";

	/**
	 * Get Created.
	 * Date this record was created
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getCreated();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_Created = new ModelColumn<>(I_CT_PendingResult.class, "Created", null);
	String COLUMNNAME_Created = "Created";

	/**
	 * Get Created By.
	 * User who created this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCreatedBy();

	String COLUMNNAME_CreatedBy = "CreatedBy";

	/**
	 * Set CT pending result.
	 * Result of a stop that waits for its proof of delivery.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_PendingResult_ID (int CT_PendingResult_ID);

	/**
	 * Get CT pending result.
	 * Result of a stop that waits for its proof of delivery.
	 *
	 * <br>Type: ID
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getCT_PendingResult_ID();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_CT_PendingResult_ID = new ModelColumn<>(I_CT_PendingResult.class, "CT_PendingResult_ID", null);
	String COLUMNNAME_CT_PendingResult_ID = "CT_PendingResult_ID";

	/**
	 * Set CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setCT_StopKey (java.lang.String CT_StopKey);

	/**
	 * Get CT stop key.
	 * Key of the stop in the Connect-Transport interface.
	 *
	 * <br>Type: String
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.lang.String getCT_StopKey();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_CT_StopKey = new ModelColumn<>(I_CT_PendingResult.class, "CT_StopKey", null);
	String COLUMNNAME_CT_StopKey = "CT_StopKey";

	/**
	 * Set CT tour.
	 * Tour in the Connect-Transport interface.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: true
	 * @deprecated Please don't use it because this is a virtual column
	 */
	@Deprecated
	void setCT_Tour_ID (int CT_Tour_ID);

	/**
	 * Get CT tour.
	 * Tour in the Connect-Transport interface.
	 *
	 * <br>Type: TableDir
	 * <br>Mandatory: false
	 * <br>Virtual Column: true
	 */
	int getCT_Tour_ID();

	ModelColumn<I_CT_PendingResult, de.metas.connecttransport.model.I_CT_Tour> COLUMN_CT_Tour_ID = new ModelColumn<>(I_CT_PendingResult.class, "CT_Tour_ID", de.metas.connecttransport.model.I_CT_Tour.class);
	String COLUMNNAME_CT_Tour_ID = "CT_Tour_ID";

	/**
	 * Set Event data.
	 * The event as JSON.
	 *
	 * <br>Type: TextLong
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setEventPayload (@Nullable java.lang.String EventPayload);

	/**
	 * Get Event data.
	 * The event as JSON.
	 *
	 * <br>Type: TextLong
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getEventPayload();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_EventPayload = new ModelColumn<>(I_CT_PendingResult.class, "EventPayload", null);
	String COLUMNNAME_EventPayload = "EventPayload";

	/**
	 * Set Event time.
	 * Time of the event according to its source.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setEventTimestamp (java.sql.Timestamp EventTimestamp);

	/**
	 * Get Event time.
	 * Time of the event according to its source.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getEventTimestamp();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_EventTimestamp = new ModelColumn<>(I_CT_PendingResult.class, "EventTimestamp", null);
	String COLUMNNAME_EventTimestamp = "EventTimestamp";

	/**
	 * Set Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setIsActive (boolean IsActive);

	/**
	 * Get Active.
	 * The record is active in the system
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isActive();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_IsActive = new ModelColumn<>(I_CT_PendingResult.class, "IsActive", null);
	String COLUMNNAME_IsActive = "IsActive";

	/**
	 * Set PDF file name.
	 * Name of the expected PDF file.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	void setPdfFileName (@Nullable java.lang.String PdfFileName);

	/**
	 * Get PDF file name.
	 * Name of the expected PDF file.
	 *
	 * <br>Type: String
	 * <br>Mandatory: false
	 * <br>Virtual Column: false
	 */
	@Nullable java.lang.String getPdfFileName();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_PdfFileName = new ModelColumn<>(I_CT_PendingResult.class, "PdfFileName", null);
	String COLUMNNAME_PdfFileName = "PdfFileName";

	/**
	 * Set Processed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setProcessed (boolean Processed);

	/**
	 * Get Processed.
	 *
	 * <br>Type: YesNo
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	boolean isProcessed();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_Processed = new ModelColumn<>(I_CT_PendingResult.class, "Processed", null);
	String COLUMNNAME_Processed = "Processed";

	/**
	 * Set Received at.
	 * Time at which the event was received.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	void setReceivedAt (java.sql.Timestamp ReceivedAt);

	/**
	 * Get Received at.
	 * Time at which the event was received.
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getReceivedAt();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_ReceivedAt = new ModelColumn<>(I_CT_PendingResult.class, "ReceivedAt", null);
	String COLUMNNAME_ReceivedAt = "ReceivedAt";

	/**
	 * Get Updated.
	 * Date this record was updated
	 *
	 * <br>Type: DateTime
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	java.sql.Timestamp getUpdated();

	ModelColumn<I_CT_PendingResult, Object> COLUMN_Updated = new ModelColumn<>(I_CT_PendingResult.class, "Updated", null);
	String COLUMNNAME_Updated = "Updated";

	/**
	 * Get Updated By.
	 * User who updated this records
	 *
	 * <br>Type: Table
	 * <br>Mandatory: true
	 * <br>Virtual Column: false
	 */
	int getUpdatedBy();

	String COLUMNNAME_UpdatedBy = "UpdatedBy";
}
