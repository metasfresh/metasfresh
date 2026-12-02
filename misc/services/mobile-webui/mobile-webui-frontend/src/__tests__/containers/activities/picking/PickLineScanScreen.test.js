import { POLICY } from '../../../../__testSupport__/picking/testPolicies';
import React from 'react';
import { render } from '@testing-library/react';
import { toast } from 'react-toastify';
import counterpart from 'counterpart';
import translations_de from '../../../../utils/translations_de';
import { setupCounterpart, trl } from '../../../../utils/translations';
import { toastErrorFromObj } from '../../../../utils/toast';
import { getScannedHUQRCodeInfo } from '../../../../api/picking';
import {
  usePostQtyPicked,
  convertScannedBarcodeToResolvedResult,
  convertScannedCULabelToResolvedResult,
  isInlineGraiCaptureEnabled,
  computeQtyUnitProps,
  computeScannedBarcodeParam,
  computeSuggestedQtyOnScan,
  computeOpenTUHeaderEntries,
  computePickFromHUQRCode,
  computeSourceHUQRCode,
} from '../../../../containers/activities/picking/PickLineScanScreen';

const mockDispatch = jest.fn();
const mockToastError = jest.fn();
jest.mock('../../../../utils/ui_trace', () => ({ trace: jest.fn() }));
jest.mock('react-redux', () => ({ ...jest.requireActual('react-redux'), useDispatch: () => mockDispatch }));
jest.mock('../../../../hooks/useMobileNavigation', () => ({ useMobileNavigation: () => ({}) }));

jest.mock('../../../../api/picking', () => ({
  ...jest.requireActual('../../../../api/picking'),
  getScannedHUQRCodeInfo: jest.fn(),
}));

//
// Tier: Jest rather than Playwright. The state under test - the HU lookup answering with an HU that
// carries no qty of the line's product - cannot be provoked through the E2E masterdata: the backend
// resolves such a label by external lot number, an attribute no test fixture (nor JsonCreateHURequest)
// can set. Mocking the one API call is the only honest way to reach the branch.
//
// A whole-TU label: the custom weight-label format from the whole-HU over-picking picking E2E spec.
// parseCustomQRCode flags every match as isTUToBePickedAsWhole, so a barcode matching this format
// takes the whole-TU branch.
const WEIGHT_LABEL_FORMAT = {
  name: 'weight label',
  parts: [
    { startPosition: 1, endPosition: 4, type: 'PRODUCT_CODE' },
    { startPosition: 5, endPosition: 10, type: 'WEIGHT_KG' },
    { startPosition: 11, endPosition: 18, type: 'LOT' },
    { startPosition: 19, endPosition: 24, type: 'PRODUCTION_DATE', dateFormat: 'yyMMdd' },
    { startPosition: 25, endPosition: 30, type: 'BEST_BEFORE_DATE', dateFormat: 'yyMMdd' },
  ],
};
// product 1234, 1.000 kg, lot 123, produced 2025-04-03, best before 2026-04-10
const WEIGHT_LABEL_BARCODE = '123400100000000123250403260410';

const resolveWeightLabelForLine = () =>
  convertScannedBarcodeToResolvedResult({
    scannedBarcode: WEIGHT_LABEL_BARCODE,
    expectedProductNo: '1234',
    customQRCodeFormats: [WEIGHT_LABEL_FORMAT],
    // the picking job + line the operator is picking - what gates the whole-TU HU lookup
    wfProcessId: 'wfProcess-1',
    lineId: 'line-1',
  });

describe('PickingLineScanScreen', () => {
  beforeEach(() => {
    getScannedHUQRCodeInfo.mockReset();
  });

  it('convertScannedBarcodeToResolvedResult', async () => {
    const scannedBarcode =
      'HU#1#{"id":"59c0e3b5845d9fca58ccd9f2a906-30926","packingInfo":{"huUnitType":"V","packingInstructionsId":101,"caption":"No Packing Item"},"product":{"id":2009297,"code":"MyCode","name":"MyProduct"},"attributes":[{"code":"HU_BestBeforeDate","displayName":"Mindesthaltbarkeit","value":"2024-04-10"},{"code":"Lot-Nummer","displayName":"Lot-Nummer","value":"010124"},{"code":"WeightNet","displayName":"Gewicht Netto","value":"180.000"}]}';

    // convertScannedBarcodeToResolvedResult is async and returns the full resolved result
    // (the parsed qrCode + the extracted pick attributes + the scannedHU unit type).
    const result = await convertScannedBarcodeToResolvedResult({
      scannedBarcode,
      expectedProductId: '2009297',
    });

    expect(result).toEqual({
      qrCode: {
        code: scannedBarcode,
        displayable: '30926',
        barcodeType: 'HU',
        isUnique: true,
        huUnitType: 'V',
        productId: '2009297',
        weightNet: 180,
        bestBeforeDate: '2024-04-10',
        lotNo: '010124',
      },
      catchWeight: 180,
      isTUToBePickedAsWhole: false,
      bestBeforeDate: '2024-04-10',
      lotNo: '010124',
      scannedHU: { huUnitType: 'V' },
    });
  });

  // The lookup resolves an HU - it just carries no pickable qty of the product this line picks. Both
  // shapes reach the UI: the backend omits productQty when the HU holds none of the product, and reports
  // 0 for a storage row that has been emptied. Without a positive qty there is nothing to bound the pick
  // by, so the whole TU would book unasked and unbounded: the scan has to fail instead.
  it.each([
    ['reports no qty at all', {}],
    ['reports a zero qty', { productQty: 0 }],
  ])('fails the scan when the whole-TU HU lookup %s of the line product', async (_caption, productQtyPart) => {
    getScannedHUQRCodeInfo.mockResolvedValue({
      huQRCode: { code: 'HU#1#{"id":"other-hu"}' },
      qtyTUs: 1,
      ...productQtyPart,
    });

    await expect(resolveWeightLabelForLine()).rejects.toEqual(trl('activities.picking.notEligibleHUBarcode'));

    expect(getScannedHUQRCodeInfo).toHaveBeenCalledWith({
      qrCode: WEIGHT_LABEL_BARCODE,
      productNo: '1234',
      wfProcessId: 'wfProcess-1',
      lineId: 'line-1',
    });
  });

  it('resolves qtyInitial from the whole-TU HU lookup when it reports a qty of the line product', async () => {
    getScannedHUQRCodeInfo.mockResolvedValue({
      huQRCode: { code: 'HU#1#{"id":"the-hu"}' },
      qtyTUs: 1,
      productQty: 3, // JsonHUInfo.productQty is a BigDecimal, so it arrives as a JSON number
    });

    const result = await resolveWeightLabelForLine();

    expect(result.isTUToBePickedAsWhole).toBe(true);
    expect(result.qtyInitial).toBe(3);
    // a whole-TU pick does not use the HU qty in the line UOM, so it is not requested
    expect(getScannedHUQRCodeInfo).toHaveBeenCalledWith(expect.not.objectContaining({ isQtyInLineUomRequested: true }));
  });

  describe('plain HU scan in CU picking', () => {
    const HU_SCAN =
      'HU#1#{"id":"59c0e3b5845d9fca58ccd9f2a906-30926","packingInfo":{"huUnitType":"V","packingInstructionsId":101,"caption":"No Packing Item"},"product":{"id":2009297,"code":"MyCode","name":"MyProduct"},"attributes":[]}';

    const resolveHUScan = ({ isLimitPickToHUQty = true, qtyToPickRemaining = 30 } = {}) =>
      convertScannedBarcodeToResolvedResult({
        scannedBarcode: HU_SCAN,
        expectedProductId: '2009297',
        expectedProductNo: '1234',
        wfProcessId: 'wfProcess-1',
        lineId: 'line-1',
        qtyToPickRemaining,
        isLimitPickToHUQty,
      });

    const mockHUInfo = ({ huQty, huQtyInLineUom }) =>
      getScannedHUQRCodeInfo.mockResolvedValue({
        productNo: '1234',
        productQty: huQty,
        productUom: 'PCE',
        productQtyInLineUom: huQtyInLineUom,
      });

    describe('pick limited to the HU qty', () => {
      it('offers and caps at the HU qty when the HU holds less than the line still needs', async () => {
        mockHUInfo({ huQty: 16, huQtyInLineUom: 16 });
        const result = await resolveHUScan();
        expect(result.qtyInitial).toBe(16);
        expect(result.qtyHU).toBe(16);
        expect(getScannedHUQRCodeInfo).toHaveBeenCalledWith(expect.objectContaining({ isQtyInLineUomRequested: true }));
      });

      it('offers at most what the line still needs when the HU holds more', async () => {
        mockHUInfo({ huQty: 1000, huQtyInLineUom: 1000 });
        const result = await resolveHUScan();
        expect(result.qtyInitial).toBe(30);
        expect(result.qtyHU).toBe(1000);
      });

      it('uses the HU qty converted to the line UOM (HU 16 pieces = 2 packs)', async () => {
        mockHUInfo({ huQty: 16, huQtyInLineUom: 2 });
        const result = await resolveHUScan({ qtyToPickRemaining: 4 });
        expect(result.qtyInitial).toBe(2);
        expect(result.qtyHU).toBe(2);
      });

      it('refuses the scan when the HU holds none of the line product', async () => {
        mockHUInfo({ huQty: 0, huQtyInLineUom: 0 });
        await expect(resolveHUScan()).rejects.toBe(trl('activities.picking.notEligibleHUBarcode'));
      });

      it('sets no HU ceiling when the backend gives no HU qty in the line UOM (it does not limit the pick)', async () => {
        mockHUInfo({ huQty: 16, huQtyInLineUom: undefined });
        const result = await resolveHUScan();
        expect(result.qtyInitial).toBeUndefined();
        expect(result.qtyHU).toBeUndefined();
      });

      it('fails the scan when the HU lookup fails, instead of offering the line qty without the HU ceiling', async () => {
        getScannedHUQRCodeInfo.mockRejectedValue(new Error('lookup failed'));
        await expect(resolveHUScan()).rejects.toThrow('lookup failed');
      });
    });

    describe('pick not limited to the HU qty', () => {
      it('does not look the HU up and keeps the dialog default (the line remaining qty)', async () => {
        getScannedHUQRCodeInfo.mockClear();
        const result = await resolveHUScan({ isLimitPickToHUQty: false });
        expect(getScannedHUQRCodeInfo).not.toHaveBeenCalled();
        expect(result.qtyInitial).toBeUndefined();
        expect(result.qtyHU).toBeUndefined();
      });
    });
  });
});

describe('PickingLineScanScreen: label-required mode label scan', () => {
  const GS = '\u001d';
  // the string the scanner sends (DataWedge without control characters), and the same label from a scanner that sends GS
  const label = `0109506000134352` + `91PTST001` + `17261107` + `10LA0000001` + `922`;
  const labelGS = `0109506000134352` + `91PTST001${GS}17261107` + `10LA0000001${GS}922`;
  const constant = (startPosition, endPosition, constantValue) => ({
    type: 'CONSTANT',
    startPosition,
    endPosition,
    constantValue,
  });
  const cuLabelFormat = {
    id: 7,
    name: 'CU label',
    parts: [
      constant(1, 2, '01'),
      constant(17, 18, '91'),
      constant(26, 27, '17'),
      constant(34, 35, '10'),
      { type: 'PRODUCT_CODE', startPosition: 19, endPosition: 25 },
      { type: 'BEST_BEFORE_DATE', startPosition: 28, endPosition: 33, dateFormat: 'yyMMdd' },
      { type: 'LOT', startPosition: 36, endPosition: 44 },
    ],
  };
  const cuLabelFormatGS = {
    id: 8,
    name: 'CU label with GS',
    parts: [
      constant(1, 2, '01'),
      constant(17, 18, '91'),
      constant(27, 28, '17'),
      constant(35, 36, '10'),
      { type: 'PRODUCT_CODE', startPosition: 19, endPosition: 25 },
      { type: 'BEST_BEFORE_DATE', startPosition: 29, endPosition: 34, dateFormat: 'yyMMdd' },
      { type: 'LOT', startPosition: 37, endPosition: 45 },
    ],
  };

  it('a label with GS separators is read with a format of the GS positions', () => {
    expect(
      convertScannedCULabelToResolvedResult({
        scannedBarcode: labelGS,
        cuLabelFormat: cuLabelFormatGS,
        expectedProductNo: 'PTST001',
      })
    ).toEqual({
      lotNo: 'LA0000001',
      bestBeforeDate: '2026-11-07',
      cuLabel: labelGS,
      isTUToBePickedAsWhole: false,
    });
  });

  it('fills lot and best-before and keeps the raw label', () => {
    expect(
      convertScannedCULabelToResolvedResult({
        scannedBarcode: label,
        cuLabelFormat,
        expectedProductNo: 'PTST001',
      })
    ).toEqual({
      lotNo: 'LA0000001',
      bestBeforeDate: '2026-11-07',
      cuLabel: label,
      isTUToBePickedAsWhole: false,
    });
  });

  it.each([
    ['another product', label, cuLabelFormat, 'OTHER01', 'activities.picking.qrcode.differentProduct'],
    ['a code of another format', 'HU#1#{}', cuLabelFormat, 'PTST001', 'picking.cuLabel.formatMismatch'],
    ['no format on the line', label, undefined, 'PTST001', 'picking.cuLabel.noFormat'],
  ])('refuses %s', (_name, scannedBarcode, format, expectedProductNo, messageKey) => {
    expect(() =>
      convertScannedCULabelToResolvedResult({ scannedBarcode, cuLabelFormat: format, expectedProductNo })
    ).toThrow(expect.objectContaining({ messageKey }));
  });

  it('a refusal carries the scanned label as context, for the UI trace', () => {
    expect(() =>
      convertScannedCULabelToResolvedResult({ scannedBarcode: 'HU#1#{}', cuLabelFormat, expectedProductNo: 'PTST001' })
    ).toThrow(expect.objectContaining({ context: { scannedLabel: 'HU#1#{}' } }));
  });
});

describe('PickingLineScanScreen: pick-time GRAI capture', () => {
  it('stays on for Manual  and is switched off in both label-required modes', () => {
    const base = { graiScanEnabled: true, tuPickingTarget: null };
    expect(isInlineGraiCaptureEnabled({ ...base, cuQtyEntryPolicy: POLICY.MANUAL })).toBe(true);
    expect(isInlineGraiCaptureEnabled({ ...base, cuQtyEntryPolicy: POLICY.SCAN_EACH_CU })).toBe(false);
    expect(isInlineGraiCaptureEnabled({ ...base, cuQtyEntryPolicy: POLICY.SCAN_ONCE_ENTER_QTY })).toBe(false);
  });

  it('keeps the rule of Manual: off when GRAI scanning is not required or a TU target is set', () => {
    expect(isInlineGraiCaptureEnabled({ graiScanEnabled: false, tuPickingTarget: null })).toBe(false);
    expect(isInlineGraiCaptureEnabled({ graiScanEnabled: true, tuPickingTarget: { caption: 'x' } })).toBe(false);
  });
});

describe('PickingLineScanScreen: GRAI scan on a label-required-mode line', () => {
  const A_GRAI = '1234567.12345.SERIAL1';

  it('opens the TU from the GRAI and does not read it as a label', async () => {
    const onGrai = jest.fn().mockResolvedValue(undefined);
    const result = await convertScannedCULabelToResolvedResult({
      scannedBarcode: A_GRAI,
      cuLabelFormat: undefined,
      expectedProductNo: 'P1',
      onGrai,
    });
    expect(onGrai).toHaveBeenCalledWith(A_GRAI);
    expect(result).toEqual({ isNextTUOpened: true });
  });

  it('is accepted with and without a label format (never refused)', async () => {
    for (const cuLabelFormat of [undefined, { id: 1, name: 'x', parts: [] }]) {
      const onGrai = jest.fn().mockResolvedValue(undefined);
      await expect(
        convertScannedCULabelToResolvedResult({
          scannedBarcode: A_GRAI,
          cuLabelFormat,
          expectedProductNo: 'P1',
          onGrai,
        })
      ).resolves.toEqual({ isNextTUOpened: true });
    }
  });

  it('a failing TU opening is reported, not swallowed', async () => {
    const onGrai = jest.fn().mockRejectedValue(new Error('boom'));
    await expect(
      convertScannedCULabelToResolvedResult({ scannedBarcode: A_GRAI, expectedProductNo: 'P1', onGrai })
    ).rejects.toThrow('boom');
  });
});

describe('PickingLineScanScreen: quantity unit follows the line picking unit from the JSON', () => {
  it('a TU line shows the TU caption and the packing item name', () => {
    expect(computeQtyUnitProps({ pickingUnit: 'TU', packingItemName: 'TU x 4 Stk' })).toEqual({
      qtyCaptionKey: 'general.QtyTU',
      packingItemName: 'TU x 4 Stk',
    });
  });

  it('a label-required-mode line that the backend reports in CU shows the CU caption and no packing item name', () => {
    expect(
      computeQtyUnitProps({
        pickingUnit: 'CU',
        packingItemName: 'TU x 4 Stk',
      })
    ).toEqual({ qtyCaptionKey: 'general.Qty', packingItemName: null });
  });
});

describe('PickingLineScanScreen: re-entry hop', () => {
  it('a CU quantity entry mode never reads the source HU of the hop as a scan', () => {
    expect(
      computeScannedBarcodeParam({ qrCode: 'HU#1#{}', cuQtyEntryPolicy: POLICY.SCAN_ONCE_ENTER_QTY })
    ).toBeUndefined();
    expect(computeScannedBarcodeParam({ qrCode: 'HU#1#{}', cuQtyEntryPolicy: POLICY.SCAN_EACH_CU })).toBeUndefined();
  });

  it('Manual and an absent mode keep the param', () => {
    expect(computeScannedBarcodeParam({ qrCode: 'HU#1#{}', cuQtyEntryPolicy: POLICY.MANUAL })).toBe('HU#1#{}');
    expect(computeScannedBarcodeParam({ qrCode: 'HU#1#{}' })).toBe('HU#1#{}');
    expect(computeScannedBarcodeParam({ qrCode: null })).toBeNull();
  });
});

describe('PickingLineScanScreen: the open TU is shown in the header', () => {
  it('a label-required-mode line with an open TU shows its caption', () => {
    expect(computeOpenTUHeaderEntries({ isLabelRequiredLine: true, tuPickingTarget: { caption: 'TU 7' } })).toEqual([
      { caption: expect.any(String), value: 'TU 7', valueTestId: 'openTU-caption' },
    ]);
  });

  it('the caption of the entry is translated in German (no English text for German operators)', () => {
    counterpart.registerTranslations('de', translations_de);
    counterpart.setLocale('de');
    try {
      const [entry] = computeOpenTUHeaderEntries({
        isLabelRequiredLine: true,
        tuPickingTarget: { caption: 'TU 7' },
      });
      expect(entry.caption).not.toBe('Current');
      expect(entry.caption).toBe('Offenes TU');
    } finally {
      counterpart.setLocale('en');
    }
  });

  it('no open TU: no entry', () => {
    expect(computeOpenTUHeaderEntries({ isLabelRequiredLine: true, tuPickingTarget: null })).toEqual([]);
  });

  it('Manual line: no entry, header unchanged', () => {
    expect(computeOpenTUHeaderEntries({ isLabelRequiredLine: false, tuPickingTarget: { caption: 'x' } })).toEqual([]);
  });
});

describe('PickingLineScanScreen: the HU the PICK event takes the CUs from', () => {
  const sourceHUQRCode = 'HU#1#{"id":"source"}';
  const label = 'RAW-CU-LABEL';

  it('a CU quantity entry mode picks from the "Kommissionieren aus" HU, never from the scanned label', () => {
    expect(
      computePickFromHUQRCode({ cuQtyEntryPolicy: POLICY.SCAN_ONCE_ENTER_QTY, sourceHUQRCode, scannedBarcode: label })
    ).toBe(sourceHUQRCode);
    expect(
      computePickFromHUQRCode({ cuQtyEntryPolicy: POLICY.SCAN_EACH_CU, sourceHUQRCode, scannedBarcode: label })
    ).toBe(sourceHUQRCode);
  });

  it('Manual and an absent mode: the scanned code is the pick-from HU', () => {
    expect(
      computePickFromHUQRCode({ cuQtyEntryPolicy: POLICY.MANUAL, sourceHUQRCode, scannedBarcode: 'HU#1#{}' })
    ).toBe('HU#1#{}');
    expect(computePickFromHUQRCode({ sourceHUQRCode, scannedBarcode: 'HU#1#{}' })).toBe('HU#1#{}');
  });

  it('the source HU comes from the screen URL, else from the job\'s "Kommissionieren aus" HU', () => {
    const activity = { dataStored: { pickFromHU: { code: 'HU#1#{"id":"job"}' } } };
    expect(computeSourceHUQRCode({ qrCode: sourceHUQRCode, activity })).toBe(sourceHUQRCode);
    expect(computeSourceHUQRCode({ qrCode: null, activity })).toBe('HU#1#{"id":"job"}');
    expect(computeSourceHUQRCode({ qrCode: undefined, activity: { dataStored: {} } })).toBeUndefined();
    expect(computeSourceHUQRCode({ qrCode: null, activity: undefined })).toBeUndefined();
  });

  it('a label-required-mode pick without any source HU is refused with the pick-from message, nothing is posted', () => {
    [POLICY.SCAN_EACH_CU, POLICY.SCAN_ONCE_ENTER_QTY].forEach((cuQtyEntryPolicy) => {
      expect(() =>
        computePickFromHUQRCode({ cuQtyEntryPolicy, sourceHUQRCode: undefined, scannedBarcode: label })
      ).toThrow(expect.objectContaining({ messageKey: 'picking.pickFromRequired' }));
    });
  });

  it('Manual without a source HU: no refusal', () => {
    expect(computePickFromHUQRCode({ cuQtyEntryPolicy: POLICY.MANUAL, scannedBarcode: 'HU#1#{}' })).toBe('HU#1#{}');
  });
});

describe('PickingLineScanScreen: no-source refusal reaches the toast', () => {
  it('a label-required-mode pick without a source HU rejects (so callers .catch it into the toast), shows the message, posts nothing', async () => {
    setupCounterpart();
    jest.spyOn(toast, 'error').mockImplementation(mockToastError);
    jest.spyOn(console, 'log').mockImplementation(() => {});
    jest.spyOn(console, 'trace').mockImplementation(() => {});

    let postQty;
    const Harness = () => {
      postQty = usePostQtyPicked({ wfProcessId: 'wf', activityId: 'a', cuQtyEntryPolicy: POLICY.SCAN_ONCE_ENTER_QTY });
      return null;
    };
    render(<Harness />);

    // same shape as the callers: onQtyChange(payload)?.catch?.(toastErrorFromObj)
    const error = await postQty({ qty: 3, scannedBarcode: 'x', barcodeType: undefined }).then(
      () => null,
      (e) => e
    );
    expect(error).toMatchObject({ name: 'UserMessageError', messageKey: 'picking.pickFromRequired' });
    toastErrorFromObj(error);

    expect(mockDispatch).not.toHaveBeenCalled();
    expect(mockToastError).toHaveBeenCalledTimes(1);
    const toastNode = mockToastError.mock.calls[0][0];
    expect(toastNode.props.message).toBe("Please scan 'Pick From' first.");
  });
});

describe('PickingLineScanScreen: Manual product mismatch stays synchronous', () => {
  it('a code of another product throws at the call (not a rejected promise), so the catch-weight scanner gives the error beep; nothing is posted', () => {
    jest.spyOn(console, 'log').mockImplementation(() => {});
    mockDispatch.mockClear();

    let postQty;
    const Harness = () => {
      postQty = usePostQtyPicked({
        wfProcessId: 'wf',
        activityId: 'a',
        expectedProductNo: 'P1',
        cuQtyEntryPolicy: POLICY.MANUAL,
      });
      return null;
    };
    render(<Harness />);

    let returned;
    expect(() => {
      returned = postQty({ qty: 1, scannedBarcode: 'x', productNo: 'OTHER', catchWeight: 5, isDone: false });
      returned?.catch?.(() => {});
    }).toThrow(expect.objectContaining({ messageKey: 'activities.picking.qrcode.differentProduct' }));
    expect(returned).toBeUndefined();
    expect(mockDispatch).not.toHaveBeenCalled();
  });
});

describe('PickingLineScanScreen: back from the TU list ("Weiteres TU" on a line without TU type)', () => {
  const pendingScan = { scannedBarcode: 'LABEL#1', qtyEntered: 4 };

  it('the kept label is scanned again on its own, no matter the hop param', () => {
    expect(
      computeScannedBarcodeParam({ qrCode: 'HU#1#{}', cuQtyEntryPolicy: POLICY.SCAN_ONCE_ENTER_QTY, pendingScan })
    ).toBe('LABEL#1');
  });

  it('without a kept scan nothing changes: a label mode never reads the hop as a scan', () => {
    expect(
      computeScannedBarcodeParam({ qrCode: 'HU#1#{}', cuQtyEntryPolicy: POLICY.SCAN_ONCE_ENTER_QTY, pendingScan: null })
    ).toBeUndefined();
  });

  it('the kept count is offered again, over the count suggested from the last booking', () => {
    expect(computeSuggestedQtyOnScan({ pendingScan, suggestedQty: 7 })).toBe(4);
    expect(computeSuggestedQtyOnScan({ pendingScan: null, suggestedQty: 7 })).toBe(7);
    expect(computeSuggestedQtyOnScan({ pendingScan: null, suggestedQty: undefined })).toBeUndefined();
    expect(
      computeSuggestedQtyOnScan({ pendingScan: { scannedBarcode: 'L', qtyEntered: '4,5' }, suggestedQty: 7 })
    ).toBe(4.5);
    expect(computeSuggestedQtyOnScan({ pendingScan: { scannedBarcode: 'L', qtyEntered: '' }, suggestedQty: 7 })).toBe(
      7
    );
  });
});
