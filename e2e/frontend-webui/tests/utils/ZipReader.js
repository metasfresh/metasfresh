import zlib from 'zlib';

const EOCD_SIGNATURE = 0x06054b50;
const CENTRAL_HEADER_SIGNATURE = 0x02014b50;
const LOCAL_HEADER_SIGNATURE = 0x04034b50;
const METHOD_STORED = 0;
const METHOD_DEFLATE = 8;

/**
 * Reads the entries of a zip file from its central directory (STORED and DEFLATE entries; no zip64, no
 * encryption). No npm dependency: `zlib.inflateRawSync` inflates the DEFLATE data.
 *
 * @param {Buffer} buffer the whole zip file
 * @returns {Array<{name: string, data: Buffer}>} the entries in central directory order
 */
export const readZipEntries = (buffer) => {
  // The end-of-central-directory record is the last 22 bytes plus an optional comment of up to 65535 bytes.
  let eocdOffset = -1;
  for (let i = buffer.length - 22; i >= Math.max(0, buffer.length - 22 - 0xffff); i--) {
    if (buffer.readUInt32LE(i) === EOCD_SIGNATURE) {
      eocdOffset = i;
      break;
    }
  }
  if (eocdOffset < 0) {
    throw new Error('not a zip file: end of central directory record not found');
  }

  const entryCount = buffer.readUInt16LE(eocdOffset + 10);
  let offset = buffer.readUInt32LE(eocdOffset + 16);
  const entries = [];

  for (let i = 0; i < entryCount; i++) {
    if (buffer.readUInt32LE(offset) !== CENTRAL_HEADER_SIGNATURE) {
      throw new Error(`bad central directory header of entry ${i} at offset ${offset}`);
    }
    const flags = buffer.readUInt16LE(offset + 8);
    const method = buffer.readUInt16LE(offset + 10);
    const compressedSize = buffer.readUInt32LE(offset + 20);
    const nameLength = buffer.readUInt16LE(offset + 28);
    const extraLength = buffer.readUInt16LE(offset + 30);
    const commentLength = buffer.readUInt16LE(offset + 32);
    const localHeaderOffset = buffer.readUInt32LE(offset + 42);
    // bit 11: the name is UTF-8 (otherwise CP437, which equals UTF-8 for ASCII names)
    const name = buffer.toString(flags & 0x800 ? 'utf8' : 'latin1', offset + 46, offset + 46 + nameLength);

    if (buffer.readUInt32LE(localHeaderOffset) !== LOCAL_HEADER_SIGNATURE) {
      throw new Error(`bad local header of entry "${name}" at offset ${localHeaderOffset}`);
    }
    const localNameLength = buffer.readUInt16LE(localHeaderOffset + 26);
    const localExtraLength = buffer.readUInt16LE(localHeaderOffset + 28);
    const dataStart = localHeaderOffset + 30 + localNameLength + localExtraLength;
    const compressed = buffer.subarray(dataStart, dataStart + compressedSize);

    let data;
    if (method === METHOD_STORED) {
      data = Buffer.from(compressed);
    } else if (method === METHOD_DEFLATE) {
      data = zlib.inflateRawSync(compressed);
    } else {
      throw new Error(`entry "${name}": unsupported compression method ${method}`);
    }
    entries.push({ name, data });

    offset += 46 + nameLength + extraLength + commentLength;
  }
  return entries;
};
