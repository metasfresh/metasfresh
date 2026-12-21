import React, { useCallback, useEffect, useRef, useState } from 'react';
import PropTypes from 'prop-types';
import cx from 'classnames';

import { trl } from '../../utils/translations';

import QtyInputField from '../QtyInputField';
import QtyReasonsRadioGroup from '../QtyReasonsRadioGroup';
import DateInput from '../DateInput';
import EditableAttributesSection from '../attributes/EditableAttributesSection';
import * as ws from '../../utils/websocket';
import { qtyInfos } from '../../utils/qtyInfos';
import { formatQtyToHumanReadableStr } from '../../utils/qtys';
import { useBooleanSetting } from '../../reducers/settings';
import BarcodeScannerComponent from '../BarcodeScannerComponent';
import { parseQRCodeString, QRCODE_ERROR_CODE_INVALID_BEST_BEFORE_DATE } from '../../utils/qrCode/hu';
import { toastError, toastErrorFromObj } from '../../utils/toast';
import { doFinally } from '../../utils';
import YesNoDialog from './YesNoDialog';
import DialogButton from './DialogButton';
import Dialog from './Dialog';
import * as uiTrace from '../../utils/ui_trace';
import Spinner from '../Spinner';
import { QTY_REJECTED_REASON_TO_IGNORE_KEY } from '../../reducers/wfProcesses';
import { PickAttribute } from '../../reducers/wfProcesses/picking/PickAttribute';
import { useSerialNos } from '../../hooks/useSerialNos';

const parseQRCodeForReview = ({ string, customQRCodeFormats }) => {
  try {
    return parseQRCodeString({ string, customQRCodeFormats });
  } catch (error) {
    console.log('Unparseable QR code', { string, error });
    const isBestBeforeDateError = error?.context?.errorCode === QRCODE_ERROR_CODE_INVALID_BEST_BEFORE_DATE;
    throw {
      messageKey: isBestBeforeDateError
        ? 'activities.picking.qrcode.invalidBestBeforeDate'
        : 'activities.picking.qrcode.invalidQRCode',
    };
  }
};

const isRealCalendarDate = (isoDate) => {
  const [year, month, day] = `${isoDate}`.split('-').map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
};

// A code that is used to receive must carry a lot and a valid best-before date: otherwise the pre-filled
// defaults would stay in the fields and be received as if they had been scanned.
const assertLotNoAndBestBeforeDateScanned = (qrCode) => {
  if (!qrCode.bestBeforeDate) {
    throw { messageKey: 'activities.picking.qrcode.missingBestBeforeDate' };
  }
  if (!isRealCalendarDate(qrCode.bestBeforeDate)) {
    throw { messageKey: 'activities.picking.qrcode.invalidBestBeforeDate' };
  }
  if (!qrCode.lotNo) {
    throw { messageKey: 'activities.picking.qrcode.missingLotNo' };
  }
};

// Catch weight with a mandatory scan AND the weight captured at receipt is received one piece at a time: the fixed qty
// of every such receipt, so each piece carries its own scanned weight, lot and best-before date.
const QTY_PER_CATCH_WEIGHT_RECEIPT = 1;

/** The offered quantity when the dialog opens */
const computeInitialQtyInfo = ({ isRepeatedBooking, qtyInitial, qtyTarget, useZeroAsInitialValue }) => {
  if (!isRepeatedBooking) {
    return qtyInfos.invalidOfNumber((useZeroAsInitialValue ? 0 : null) ?? qtyInitial ?? qtyTarget);
  }
  return qtyInitial != null
    ? qtyInfos.invalidOfNumber(qtyInitial)
    : qtyInfos.invalidOf({ qtyInputString: '', prevQtyInfo: null });
};

const GetQuantityDialog = ({
  readOnly: readOnlyParam = false,
  hideQtyInput = false,
  //
  userInfo,
  qtyTarget,
  qtyTargetCaption,
  totalQty,
  qtyAlreadyOnScale,
  qtyCaption,
  qtyInitial,
  packingItemName,
  uom,
  qtyRejectedReasons,
  scaleDevice,
  scaleTolerance,
  //
  catchWeight: catchWeightParam,
  catchWeightUom,
  customQRCodeFormats,
  isCatchWeightScanMandatory = false,
  isOnePiecePerScan = false,
  //
  readAttributes = [],
  readOnlyAttributes = [],
  isRepeatedBooking = false,
  isLotAndBestBeforeShownReadOnly = false,
  isSubmitOnEnter = true,
  confirmCaptionKey = 'activities.picking.confirmDone',
  bestBeforeDate: bestBeforeDateParam = '',
  lotNo: lotNoParam = '',
  serialNos: serialNosParam = [],
  editableAttributes = [],
  editableAttributesInitialValues,
  isShowCloseTargetButton = false,
  nextTUActions,
  //
  validateQtyEntered,
  getConfirmationPromptForQty,
  onQtyChange,
  onCloseDialog,
}) => {
  const isShowBestBeforeDate = isLotAndBestBeforeShownReadOnly || readAttributes.includes(PickAttribute.BestBeforeDate);
  const isShowSerialNo = readAttributes.includes(PickAttribute.SerialNo);

  // Manufacturing-receipt case: the dialog additionally renders editable-attribute rows (below the
  // qty rows, in the same `.table-container`). Both render as plain `.table`s — identical to how the
  // SAME GetQuantityDialog renders for picking (UnpickPanel, ScanHUAndGetQtyComponent,
  // catch-weight/serial-no capture) — so the mfg labels match picking's exactly. This flag only gates
  // whether the editable-attribute values are included in the confirm payload.
  const hasEditableAttributes = editableAttributes.length > 0;

  // no implicit form submit by secondary buttons
  const buttonType = isSubmitOnEnter ? undefined : 'button';

  const [isProcessing, setProcessing] = useState(false);
  const [confirmationDialogProps, setConfirmationDialogProps] = useState({
    promptQuestion: '',
    onQtyChangePayload: undefined,
  });

  const allowManualInput = useBooleanSetting('qtyInput.AllowManualInputWhenScaleDeviceExists');
  const doNotValidateQty = useBooleanSetting('qtyInput.DoNotValidate');
  const useZeroAsInitialValue = useBooleanSetting('qtyInput.useZeroAsInitialValue');

  const useCatchWeight = !scaleDevice && catchWeightUom;
  // Mandatory scan: the operator cannot leave the scanner without a scan, and the scan only fills the fields for review.
  // The caller passes the backend's effective flag. It does not imply a weight to capture: without a catch-weight UOM
  // (weight captured later, at picking) the scan fills only Lot-Nr and MHD, and no weight is shown or sent.
  const isScanForReview = isCatchWeightScanMandatory;
  // The scanned label's lot is taken over and stays editable, whatever the lot-number setting. Otherwise a lot that is
  // not editable is shown read-only (if previewed) and generated by the receipt, so it is not sent.
  const isLotNoEditable = readAttributes.includes(PickAttribute.LotNo) || isScanForReview;
  const isShowLotNo =
    isLotAndBestBeforeShownReadOnly ||
    isLotNoEditable ||
    (readOnlyAttributes.includes(PickAttribute.LotNo) && !!lotNoParam);
  // lot and best-before shown read-only come from outside (e.g. a scanned label) and are sent as they are
  const isLotNoSent = isLotNoEditable || isLotAndBestBeforeShownReadOnly;

  const [qtyInfo, setQtyInfo] = useState(
    isOnePiecePerScan
      ? qtyInfos.invalidOfNumber(QTY_PER_CATCH_WEIGHT_RECEIPT)
      : computeInitialQtyInfo({ isRepeatedBooking, qtyInitial, qtyTarget, useZeroAsInitialValue })
  );
  const [rejectedReason, setRejectedReason] = useState(computeDefaultQtyRejectedReason(qtyRejectedReasons));
  const [useScaleDevice, setUseScaleDevice] = useState(!!scaleDevice);

  const [catchWeight, setCatchWeight] = useState(
    qtyInfos.invalidOfNumber(useZeroAsInitialValue ? 0 : catchWeightParam)
  );
  const [showCatchWeightQRCodeReader, setShowCatchWeightQRCodeReader] = useState(!!useCatchWeight || isScanForReview);
  const [scannedQRCodeInfo, setScannedQRCodeInfo] = useState(null);

  const onQtyEntered = (qtyInfo) => setQtyInfo(qtyInfo);
  const onReasonSelected = (reason) => setRejectedReason(reason);
  const onCatchWeightEntered = (qtyInfo) => setCatchWeight(qtyInfo);

  const [bestBeforeDate, setBestBeforeDate] = useState(bestBeforeDateParam ?? '');
  const [isBestBeforeDateValid, setIsBestBeforeDateValid] = useState(true);
  const onBestBeforeDateEntered = ({ date, isValid }) => {
    setBestBeforeDate(date);
    setIsBestBeforeDateValid(isValid);
  };

  const [lotNo, setLotNo] = useState(lotNoParam ?? '');
  const onLotNoEntered = (e) => {
    const lotNoNew = e.target.value ? e.target.value : '';
    //console.log('onLotNoEntered', { lotNoNew, e });
    setLotNo(lotNoNew);
  };

  // Generic, per-attribute-code editable-attribute values (e.g. mfg receive) — collected as a
  // `{ [code]: value }` map, already excluding empty/invalid entries (EditableAttributesSection's
  // own contract). Not shown/used unless a caller passes `editableAttributes`.
  const [attributeValues, setAttributeValues] = useState({});

  // Serial numbers: one per picked unit (required count = entered qty). Captured via a live
  // multi-scan screen (chips + "X of N"), mirroring the GRAI scan UX. Manual entry is the
  // BarcodeScannerComponent fallback; duplicate scans are deduped with an error toast.
  const serialNoRequiredCount = computeSerialNoRequiredCount(qtyInfo);
  const {
    serialNos,
    assignedSerialNos,
    extraSerialNos,
    isComplete: isSerialNosComplete,
    addSerialNos,
    removeSerialNo,
  } = useSerialNos({ requiredCount: serialNoRequiredCount, initialSerialNos: serialNosParam });
  const [showSerialNoScanner, setShowSerialNoScanner] = useState(false);
  const onSerialNoScanned = (result) => {
    const scanned = result?.scannedBarcode ?? '';
    if (!scanned) return;
    if (serialNos.includes(scanned)) {
      toastError({ messageKey: 'activities.picking.serialNoAlreadyScanned' });
      return;
    }
    addSerialNos([scanned]);
    // stay in the scan view to keep accumulating (live multi-scan); operator taps Done to return
  };

  const isQtyRejectedRequired =
    !isRepeatedBooking && Array.isArray(qtyRejectedReasons) && qtyRejectedReasons.length > 0;
  const qtyRejected =
    isQtyRejectedRequired && qtyInfos.isValid(qtyInfo)
      ? Math.max(qtyTarget - qtyInfos.toNumberOrString(qtyInfo), 0)
      : 0;

  const isQtyValid =
    doNotValidateQty ||
    (qtyInfo?.isQtyValid &&
      (qtyRejected === 0 || rejectedReason != null) &&
      (!useCatchWeight || catchWeight?.isQtyValid));
  const allValid =
    (readOnlyParam ||
      (isQtyValid && (!isShowBestBeforeDate || isBestBeforeDateValid) && (!isShowSerialNo || isSerialNosComplete))) &&
    !isProcessing;
  const readOnly = readOnlyParam || isProcessing;
  const isLabelAttributeReadOnly = readOnly || isLotAndBestBeforeShownReadOnly;

  // `getConfirmationPromptForQty` is generic: callers (e.g. the manufacturing issue step-scan screen,
  // mirroring the picking over-pick prompt) decide whether/what to prompt, using the qty entered plus
  // the rejected-qty context this dialog alone knows about (the selected rejection reason and its qty).
  const getConfirmationPrompt = useCallback(
    async (qtyInput) => {
      return (
        getConfirmationPromptForQty &&
        (await getConfirmationPromptForQty(qtyInput, { qtyRejected, rejectedReason, uom }))
      );
    },
    [getConfirmationPromptForQty, qtyRejected, rejectedReason, uom]
  );

  const fireOnQtyChange = useCallback(
    (payload) => {
      setProcessing(true);
      try {
        const promise = onQtyChange(payload)?.catch?.((error) => toastErrorFromObj(error));
        doFinally(promise, () => setProcessing(false));
      } catch (error) {
        setProcessing(false);
        throw error;
      }
    },
    [onQtyChange]
  );

  const onDialogYes = async ({ isCloseTarget }) => {
    if (isProcessing) return;

    if (allValid) {
      const inputQtyEnteredAndValidated = isOnePiecePerScan
        ? QTY_PER_CATCH_WEIGHT_RECEIPT
        : qtyInfos.toNumberOrString(qtyInfo);

      let qtyEnteredAndValidated = inputQtyEnteredAndValidated;
      if (!!qtyAlreadyOnScale && typeof inputQtyEnteredAndValidated === 'number') {
        qtyEnteredAndValidated = Math.max(inputQtyEnteredAndValidated - qtyAlreadyOnScale, 0);
      }

      const onQtyChangePayload = {
        qtyEnteredAndValidated: qtyEnteredAndValidated,
        qtyRejected,
        qtyRejectedReason: qtyRejected > 0 ? rejectedReason : null,
        catchWeight: useCatchWeight ? qtyInfos.toNumberOrString(catchWeight) : null,
        catchWeightUom: useCatchWeight ? catchWeightUom : null,
        // undefined = the value stays as it is. Best-before: sent only when its field is shown.
        // Lot: sent when it is editable (isLotNoEditable) or lot and best-before are shown read-only from outside (isLotAndBestBeforeShownReadOnly);
        // not sent when the lot is only previewed read-only via readOnlyAttributes (the receipt generates it).
        // A sent field carries its value ('' when cleared).
        bestBeforeDate: isShowBestBeforeDate ? bestBeforeDate : undefined,
        lotNo: isLotNoSent ? lotNo : undefined,
        serialNos: isShowSerialNo ? serialNos : null,
        attributeValues: hasEditableAttributes ? attributeValues : null,
        isCloseTarget: !!isCloseTarget,
        ...scannedQRCodeInfo,
      };
      uiTrace.putContext(onQtyChangePayload);

      const confirmationPrompt = await getConfirmationPrompt(qtyEnteredAndValidated);
      if (confirmationPrompt) {
        setConfirmationDialogProps({
          promptQuestion: confirmationPrompt,
          onQtyChangePayload,
        });
        return;
      }

      fireOnQtyChange(onQtyChangePayload);
    }
  };

  // The Done button submits the form (see onSubmit), so the confirm is traced here, as the Done button click.
  const onConfirmDoneTraced = uiTrace.traceFunction(() => onDialogYes({ isCloseTarget: false }), {
    eventName: 'dialogButtonClick',
    captionKey: 'activities.picking.confirmDone',
    caption: trl('activities.picking.confirmDone'),
    testId: 'done-button',
  });

  // Overwrites the pre-filled values with the scanned ones and shows them for review; the operator confirms.
  // Without one piece per scan the entered quantity is kept: the scanned label of the last block only sets Lot-Nr and
  // MHD for the whole receipt.
  const fillFieldsFromScannedQRCode = ({ qrCode, scannedBarcode }) => {
    if (isOnePiecePerScan) {
      setQtyInfo(qtyInfos.invalidOfNumber(QTY_PER_CATCH_WEIGHT_RECEIPT));
    }
    if (useCatchWeight) {
      setCatchWeight(qtyInfos.invalidOfNumber(qrCode.weightNet));
    }
    if (qrCode.lotNo != null) {
      setLotNo(qrCode.lotNo);
    }
    if (qrCode.bestBeforeDate != null) {
      setBestBeforeDate(qrCode.bestBeforeDate);
      setIsBestBeforeDateValid(true);
    }
    setScannedQRCodeInfo({
      productionDate: qrCode.productionDate,
      barcodeType: qrCode.barcodeType,
      barcode: scannedBarcode, // i.e. the catch weight QR code
    });
    uiTrace.putContext({ scannedBarcode, isFilledForReview: true });
    setShowCatchWeightQRCodeReader(false);
  };

  const readQtyFromQrCode = useCallback(
    async (result) => {
      const qrCode = isScanForReview
        ? parseQRCodeForReview({ string: result.scannedBarcode, customQRCodeFormats })
        : parseQRCodeString({ string: result.scannedBarcode, customQRCodeFormats });
      // Without a weight to capture the label's weight is ignored, so a label is not rejected for it.
      const isWeightRequired = !isScanForReview || !!useCatchWeight;
      if (isWeightRequired) {
        if (!qrCode.weightNet || !qrCode.weightNetUOM) {
          throw { messageKey: 'activities.picking.qrcode.missingQty' };
        }
        if (qrCode.weightNetUOM !== catchWeightUom) {
          throw { messageKey: 'activities.picking.qrcode.differentUOM' };
        }
      }

      if (isScanForReview) {
        assertLotNoAndBestBeforeDateScanned(qrCode);
        fillFieldsFromScannedQRCode({ qrCode, scannedBarcode: result.scannedBarcode });
        return;
      }

      const onQtyChangePayload = {
        qtyEnteredAndValidated: 1,
        catchWeight: qrCode.weightNet,
        catchWeightUom: catchWeightUom,
        bestBeforeDate: qrCode.bestBeforeDate,
        productionDate: qrCode.productionDate,
        lotNo: qrCode.lotNo,
        productNo: qrCode.productNo,
        barcodeType: qrCode.barcodeType,
        barcode: result.scannedBarcode, // i.e. the catch weight QR code
        isDone: false,
      };
      uiTrace.putContext(onQtyChangePayload);

      const confirmationPrompt = await getConfirmationPrompt(1);

      if (confirmationPrompt) {
        setConfirmationDialogProps({
          promptQuestion: confirmationPrompt,
          onQtyChangePayload,
        });
        return;
      }

      // console.log('readQtyFromQrCode', { qrCode, result, catchWeightUom });
      fireOnQtyChange(onQtyChangePayload);
    },
    [catchWeightUom, fireOnQtyChange, isScanForReview, useCatchWeight]
  );

  const wsClientRef = useRef(null);
  useEffect(() => {
    if (scaleDevice && useScaleDevice) {
      if (!wsClientRef.current) {
        wsClientRef.current = ws.connectAndSubscribe({
          topic: scaleDevice.websocketEndpoint,
          debug: false,
          onWebsocketMessage: (message) => {
            if (useScaleDevice) {
              const { value } = JSON.parse(message.body);

              const newQtyCandidate = qtyInfos.invalidOfNumber(value);

              setQtyInfo((prev) => {
                if (!prev || newQtyCandidate.qty !== prev.qty) {
                  return newQtyCandidate;
                }

                return prev;
              });
            }
          },
          headers: {
            qtyTarget: totalQty || '0',
            positiveTolerance: scaleTolerance?.positiveTolerance || '0',
            negativeTolerance: scaleTolerance?.negativeTolerance || '0',
            uom: uom,
          },
        });
      }
    }

    return () => {
      if (wsClientRef.current) {
        ws.disconnectClient(wsClientRef.current);
        wsClientRef.current = null;
      }
    };
  }, [scaleDevice, useScaleDevice]);

  const isCustomView = () => {
    return showCatchWeightQRCodeReader || showSerialNoScanner;
  };

  const getCustomView = () => {
    if (showCatchWeightQRCodeReader) {
      return getQRCodeCatchWeightView();
    } else if (showSerialNoScanner) {
      return getSerialNoScanView();
    } else {
      return <></>;
    }
  };

  const getQRCodeCatchWeightView = () => {
    return (
      <>
        <table className="table">
          <tbody>
            {qtyTargetCaption && (
              <tr>
                <th>{qtyTargetCaption}</th>
                <td data-testid="qty-target" data-internalvalue={qtyTarget} data-internalvalue-uom={uom}>
                  {formatQtyToHumanReadableStr({ qty: Math.max(qtyTarget, 0), uom })}
                </td>
              </tr>
            )}
            {userInfo &&
              userInfo.map((item) => (
                <tr key={computeKeyFromUserInfoItem(item)}>
                  <th>{computeCaptionFromUserInfoItem(item)}</th>
                  <td data-testid={computeKeyFromUserInfoItem(item)}>{item.value}</td>
                </tr>
              ))}
            <tr>
              <td colSpan="2">
                <BarcodeScannerComponent
                  customQRCodeFormats={customQRCodeFormats}
                  onResolvedResult={readQtyFromQrCode}
                />
              </td>
            </tr>
          </tbody>
        </table>
        <div className="buttons is-centered">
          {!isScanForReview && (
            <DialogButton
              captionKey="activities.picking.switchToManualInput"
              onClick={() => setShowCatchWeightQRCodeReader(false)}
              testId="switchToManualInput-button"
            />
          )}
          <DialogButton
            captionKey="general.closeText"
            className="is-danger"
            onClick={onCloseDialog}
            testId="done-button"
          />
        </div>
      </>
    );
  };

  const renderSerialNoCount = () => (
    <div className="serialNo-count" data-testid="serialNo-count">
      {trl('activities.picking.serialNoCount', {
        scanned: assignedSerialNos.length,
        total: serialNoRequiredCount,
      })}
      {extraSerialNos.length > 0 && (
        <span className="serialNo-count-extra" data-testid="serialNo-count-extra">
          {' '}
          {trl('activities.picking.serialNoCountExtra', { extra: extraSerialNos.length })}
        </span>
      )}
    </div>
  );

  const renderSerialNoChips = () => (
    <div className="serialNo-chip-list" data-testid="serialNo-chip-list">
      {assignedSerialNos.map((sn) => (
        <SerialNoChip key={sn} value={sn} onRemove={() => removeSerialNo(sn)} disabled={readOnly} />
      ))}
      {extraSerialNos.map((sn) => (
        <SerialNoChip key={sn} value={sn} extra onRemove={() => removeSerialNo(sn)} disabled={readOnly} />
      ))}
    </div>
  );

  const getSerialNoScanView = () => {
    return (
      <>
        {/* Live multi-scan: the scanner stays open; each scan adds a chip and "X of N" advances.
            Mirrors the GRAI scan UX. The operator taps Done to return to the qty dialog. */}
        <div className="serialNo-scan-view">
          <BarcodeScannerComponent
            onResolvedResult={onSerialNoScanned}
            inputPlaceholderText={trl('activities.picking.scanSerialNo')}
          />
        </div>
        {renderSerialNoCount()}
        {renderSerialNoChips()}
        <div className="buttons is-centered">
          <DialogButton
            captionKey="activities.picking.serialNoScanDone"
            className="is-success"
            onClick={() => setShowSerialNoScanner(false)}
            testId="serialNo-scan-done-button"
          />
        </div>
      </>
    );
  };

  if (confirmationDialogProps?.promptQuestion && confirmationDialogProps.onQtyChangePayload) {
    return (
      <YesNoDialog
        promptQuestion={confirmationDialogProps.promptQuestion}
        onYes={() => {
          fireOnQtyChange(confirmationDialogProps.onQtyChangePayload);
          setConfirmationDialogProps(undefined);
        }}
        onNo={() => setConfirmationDialogProps(undefined)}
      />
    );
  }

  return (
    <div>
      {isProcessing && <Spinner />}
      <Dialog className="get-qty-dialog fits-screen">
        {isCustomView() && getCustomView()}
        {!isCustomView() && (
          <form
            onSubmit={(event) => {
              event.preventDefault(); // never navigate; Done / Enter confirm exactly once, here
              // isSubmitOnEnter=false: the submit itself does not book; Done (its onClick) does. Done stays the form's
              // default button, so Enter in a field still reaches it through the browser's implicit click on Done.
              return isSubmitOnEnter ? onConfirmDoneTraced() : undefined;
            }}
          >
            {/* The qty rows and (mfg-receipt case) the editable-attribute rows render inside ONE
                `.table-container` as plain `.table`s — the SAME rendering picking uses. Label
                typography must be IDENTICAL to picking: a plain Bulma `.table` (~1rem, regular
                weight), NOT the bumped-up `view-header is-size-6` (1.5rem bold) an earlier iteration
                applied here. Shared `.table-container .table` base rules (get-qty-dialog.scss:
                width, 45% label column, label wrap) already apply to both picking and mfg, so the
                qty labels, the editable-attribute labels and picking's labels all line up as one
                uniform grid with identical typography. */}
            <div className="table-container">
              <table className="table">
                <tbody>
                  {qtyTargetCaption && (
                    <tr>
                      <th>{qtyTargetCaption}</th>
                      <td data-testid="qty-target" data-internalvalue={qtyTarget} data-internalvalue-uom={uom}>
                        {formatQtyToHumanReadableStr({ qty: Math.max(qtyTarget, 0), uom })}
                      </td>
                    </tr>
                  )}
                  {userInfo &&
                    userInfo.map((item) => (
                      <tr key={computeKeyFromUserInfoItem(item)}>
                        <th>{computeCaptionFromUserInfoItem(item)}</th>
                        <td data-testid={computeKeyFromUserInfoItem(item)}>{item.value}</td>
                      </tr>
                    ))}
                  {!hideQtyInput && (
                    <tr>
                      <th>{qtyCaption ?? trl('general.Qty')}</th>
                      <td>
                        <QtyInputField
                          id="qty-input"
                          qty={qtyInfos.toNumberOrString(qtyInfo)}
                          uom={uom}
                          validateQtyEntered={validateQtyEntered}
                          readonly={useScaleDevice || isOnePiecePerScan || readOnly}
                          onQtyChange={onQtyEntered}
                          isRequestFocus={true}
                        />
                      </td>
                    </tr>
                  )}
                  {packingItemName && (
                    <tr>
                      <th>{trl('general.PackingItemName')}</th>
                      <td id="packing-name">{packingItemName}</td>
                    </tr>
                  )}
                  {scaleDevice && allowManualInput && (
                    <tr>
                      <td colSpan="2">
                        <div className="buttons has-addons">
                          <button
                            type="button"
                            className={cx('button', {
                              'is-success': useScaleDevice,
                              'is-selected': useScaleDevice,
                            })}
                            onClick={() => setUseScaleDevice(true)}
                          >
                            {scaleDevice.caption}
                          </button>
                          <button
                            type="button"
                            className={cx('button', {
                              'is-success': !useScaleDevice,
                              'is-selected': !useScaleDevice,
                            })}
                            onClick={() => setUseScaleDevice(false)}
                          >
                            Manual
                          </button>
                        </div>
                      </td>
                    </tr>
                  )}
                  {isShowBestBeforeDate && (
                    <tr>
                      <th>{trl('general.BestBeforeDate')}</th>
                      <td>
                        <div className="field">
                          <div className="control">
                            <DateInput
                              testId="bestBeforeDate"
                              type="date"
                              value={bestBeforeDate}
                              disabled={isLabelAttributeReadOnly}
                              onChange={onBestBeforeDateEntered}
                            />
                          </div>
                        </div>
                      </td>
                    </tr>
                  )}
                  {isShowLotNo && (
                    <tr>
                      <th>{trl('general.LotNo')}</th>
                      <td>
                        <div className="field">
                          <div className="control">
                            <input
                              data-testid="lotNo"
                              className="input"
                              type="text"
                              value={lotNo}
                              disabled={isLabelAttributeReadOnly || !isLotNoEditable}
                              onChange={onLotNoEntered}
                            />
                          </div>
                        </div>
                      </td>
                    </tr>
                  )}
                  {isShowSerialNo && (
                    <tr>
                      <th>{trl('general.SerialNo')}</th>
                      <td>
                        <div className="serialNo-scanned">
                          {/* "X of N" count + the scanned serials as removable chips, then a
                              full-width button into the live multi-scan view. Mirrors the GRAI
                              multi-scan feel; one serial per picked unit. */}
                          {renderSerialNoCount()}
                          {serialNos.length > 0 && renderSerialNoChips()}
                          <DialogButton
                            captionKey={
                              serialNos.length > 0
                                ? 'activities.picking.scanSerialNoAgain'
                                : 'activities.picking.scanSerialNo'
                            }
                            className="is-fullwidth"
                            onClick={() => setShowSerialNoScanner(true)}
                            testId={serialNos.length > 0 ? 'serialNo-scan-again-button' : 'serialNo-scan-button'}
                            disabled={readOnly}
                          />
                        </div>
                      </td>
                    </tr>
                  )}
                  {useCatchWeight && (
                    <tr>
                      <th>{trl('general.CatchWeight')}</th>
                      <td>
                        <>
                          <QtyInputField
                            id="catch-weight"
                            qty={qtyInfos.toNumberOrString(catchWeight)}
                            uom={catchWeightUom}
                            onQtyChange={onCatchWeightEntered}
                            readonly={readOnly}
                          />
                          <DialogButton
                            captionKey="activities.picking.switchToQrCodeInput"
                            className="button"
                            type={buttonType}
                            onClick={() => setShowCatchWeightQRCodeReader(true)}
                          />
                        </>
                      </td>
                    </tr>
                  )}
                  {isScanForReview && !useCatchWeight && (
                    <tr>
                      <td colSpan={2}>
                        {/* without a weight row the rescan is offered on its own, e.g. after scanning a wrong label */}
                        <DialogButton
                          captionKey="activities.picking.switchToQrCodeInput"
                          className="button"
                          onClick={() => setShowCatchWeightQRCodeReader(true)}
                        />
                      </td>
                    </tr>
                  )}
                  {qtyRejected > 0 && (
                    <>
                      <tr>
                        <th>{trl('general.QtyRejected')}</th>
                        <td id="qty-rejected">{formatQtyToHumanReadableStr({ qty: qtyRejected, uom })}</td>
                      </tr>
                      <tr>
                        <td colSpan={2}>
                          <QtyReasonsRadioGroup
                            reasons={qtyRejectedReasons}
                            selectedReason={rejectedReason}
                            disabled={qtyRejected === 0}
                            onReasonSelected={onReasonSelected}
                          />
                        </td>
                      </tr>
                    </>
                  )}
                </tbody>
              </table>
              {/* Second table in the SAME container: a plain `.table` sharing the container's base
                  rules (width, 45% label column, label wrap), so its labels render with the same
                  ~1rem typography as the qty rows above and as picking. */}
              <EditableAttributesSection
                attributes={editableAttributes}
                initialValuesByCode={editableAttributesInitialValues}
                disabled={readOnly}
                onFieldChange={setAttributeValues}
              />
            </div>
            <div className="buttons is-centered">
              {isShowCloseTargetButton && (
                <>
                  <DialogButton
                    captionKey="activities.picking.confirmDoneAndCloseTarget"
                    className="is-success"
                    disabled={!allValid}
                    type={buttonType}
                    onClick={() => onDialogYes({ isCloseTarget: true })}
                  />
                  <br />
                </>
              )}
              <DialogButton
                captionKey={confirmCaptionKey}
                className="is-success"
                disabled={!allValid}
                testId="done-button"
                type="submit"
                onClick={isSubmitOnEnter ? undefined : onConfirmDoneTraced}
              />
              <DialogButton
                captionKey="general.cancelText"
                className="is-danger"
                disabled={isProcessing}
                type={buttonType}
                onClick={onCloseDialog}
                testId="cancel-button"
              />
              {typeof nextTUActions === 'function'
                ? nextTUActions({ qtyEntered: qtyInfos.toNumberOrString(qtyInfo) })
                : nextTUActions}
            </div>
          </form>
        )}
      </Dialog>
    </div>
  );
};

const computeKeyFromUserInfoItem = ({ caption = null, captionKey = null, value }) => {
  return `userInfo_${caption || captionKey || value || '?'}`;
};

const computeCaptionFromUserInfoItem = ({ caption = null, captionKey = null }) => {
  if (caption) {
    return caption;
  } else if (captionKey) {
    return trl(captionKey);
  } else {
    // shall not happen
    return '';
  }
};

// Required serial count = the entered pick quantity (one serial per unit). 0 when qty not yet a
// positive number (the qty gate keeps the dialog from confirming until a valid qty is entered).
const computeSerialNoRequiredCount = (qtyInfo) => {
  // toNumberOrString may yield a number or a numeric string depending on validation state — coerce both.
  const n = Number(qtyInfos.toNumberOrString(qtyInfo));
  return Number.isFinite(n) && n > 0 ? Math.round(n) : 0;
};

// A scanned-serial chip: middle-truncated value (leading + last 4, like "SN-0001…6789") + a remove
// button. `extra` styles serials scanned beyond the required count (they block confirm).
const SerialNoChip = ({ value, extra = false, disabled = false, onRemove }) => (
  <div className={cx('serialNo-chip', { 'serialNo-chip--extra': extra })} data-testid="serialNo-chip">
    {/* Middle-truncate on overflow: keep the leading chars + the always-visible last 4 (e.g.
        "SN-0001…6789"); split spans keep the full value as textContent. */}
    <span className="serialNo-chip-text" title={value}>
      <span className="serialNo-chip-text-head">{value.slice(0, -4)}</span>
      <span className="serialNo-chip-text-tail">{value.slice(-4)}</span>
    </span>
    {!disabled && (
      <button
        type="button"
        className="serialNo-chip-remove"
        data-testid="serialNo-chip-remove"
        onClick={onRemove}
        aria-label="remove"
      >
        ✕
      </button>
    )}
  </div>
);
SerialNoChip.propTypes = {
  value: PropTypes.string.isRequired,
  extra: PropTypes.bool,
  disabled: PropTypes.bool,
  onRemove: PropTypes.func.isRequired,
};

const computeDefaultQtyRejectedReason = (qtyRejectedReasons) => {
  if (!Array.isArray(qtyRejectedReasons) || qtyRejectedReasons.length <= 0) {
    return null;
  }

  const defaultReason = qtyRejectedReasons.find((reason) => reason.key === QTY_REJECTED_REASON_TO_IGNORE_KEY);
  return defaultReason?.key ?? null;
};

GetQuantityDialog.propTypes = {
  // Properties
  hideQtyInput: PropTypes.bool,
  readOnly: PropTypes.bool,
  userInfo: PropTypes.array,
  /** translation key of the caption of the confirm button; the default is the plain "OK" / "Done" */
  confirmCaptionKey: PropTypes.string,
  qtyTarget: PropTypes.number.isRequired,
  qtyTargetCaption: PropTypes.string,
  totalQty: PropTypes.number,
  qtyAlreadyOnScale: PropTypes.number,
  qtyCaption: PropTypes.string,
  qtyInitial: PropTypes.number,
  packingItemName: PropTypes.string,
  uom: PropTypes.string.isRequired,
  qtyRejectedReasons: PropTypes.arrayOf(PropTypes.object),
  scaleDevice: PropTypes.object,
  scaleTolerance: PropTypes.object,
  catchWeight: PropTypes.number,
  catchWeightUom: PropTypes.string,
  readAttributes: PropTypes.array,
  // shown but not editable; only LotNo is supported (shown disabled, not sent)
  readOnlyAttributes: PropTypes.array,
  // Behaviour switches (the caller maps its own mode onto them)
  /** the dialog is reopened after every booking: the open quantity is not offered, no rejection is asked */
  isRepeatedBooking: PropTypes.bool,
  /** lot and best-before are always shown and come from outside (e.g. a scanned label) */
  isLotAndBestBeforeShownReadOnly: PropTypes.bool,
  /** true = submitting the form (Enter in a field or Done) books; false = the submit itself books nothing, only Done's click does (Enter in a field still reaches Done through the browser's implicit click on the default button) */
  isSubmitOnEnter: PropTypes.bool,
  bestBeforeDate: PropTypes.string,
  lotNo: PropTypes.string,
  serialNos: PropTypes.arrayOf(PropTypes.string),
  editableAttributes: PropTypes.array,
  // { [attributeCode]: value } pre-filled into the editable-attribute rows; see EditableAttributesSection
  editableAttributesInitialValues: PropTypes.object,
  isShowCloseTargetButton: PropTypes.bool,
  /** the node as is, or a function `({ qtyEntered }) => node` for a button that needs the count typed so far */
  nextTUActions: PropTypes.oneOfType([PropTypes.node, PropTypes.func]),
  customQRCodeFormats: PropTypes.array,
  // Catch-weight only: an L&M QR code must be scanned; the scan fills the fields for review instead of confirming.
  // With catchWeightUom the scan also fills the weight; without it only Lot-Nr and MHD.
  // The backend's effective flag; it does not imply a weight to capture (see catchWeightUom).
  isCatchWeightScanMandatory: PropTypes.bool,
  // The backend's flag (scan required AND weight captured at receipt): each receipt is one piece, qty fixed at 1.
  // Otherwise the qty (e.g. the number of blocks) stays editable and one scan of the last block sets Lot-Nr and MHD.
  isOnePiecePerScan: PropTypes.bool,

  // Callbacks
  validateQtyEntered: PropTypes.func,
  getConfirmationPromptForQty: PropTypes.func,
  onQtyChange: PropTypes.func.isRequired,
  onCloseDialog: PropTypes.func,
};

export default GetQuantityDialog;
