/*
 * Copyright (C) 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package androidx.media3.extractor.ogg;

import static androidx.media3.test.utils.TestUtil.getByteArray;
import static com.google.common.truth.Truth.assertThat;

import android.util.Base64;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Metadata;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.PositionHolder;
import androidx.media3.extractor.metadata.flac.PictureFrame;
import androidx.media3.extractor.metadata.vorbis.VorbisComment;
import androidx.media3.test.utils.ExtractorAsserts;
import androidx.media3.test.utils.FakeExtractorInput;
import androidx.media3.test.utils.FakeExtractorOutput;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Tests for {@link OggExtractor} that test specific behaviours and don't need to be parameterized.
 *
 * <p>For parameterized tests using {@link ExtractorAsserts} see {@link
 * OggExtractorParameterizedTest}.
 */
@RunWith(AndroidJUnit4.class)
public final class OggExtractorNonParameterizedTest {

  @Test
  public void read_afterEndOfInput_doesNotThrowIllegalState() throws Exception {
    byte[] data =
        getByteArray(ApplicationProvider.getApplicationContext(), "media/ogg/bear_flac.ogg");
    FakeExtractorInput input = new FakeExtractorInput.Builder().setData(data).build();
    OggExtractor oggExtractor = new OggExtractor();
    oggExtractor.init(new FakeExtractorOutput());
    // We feed data to the extractor until the end of input is reached.
    while (oggExtractor.read(input, new PositionHolder()) != Extractor.RESULT_END_OF_INPUT) {}
    // We call read again to check that it does not throw an IllegalStateException.
    assertThat(oggExtractor.read(input, new PositionHolder())).isEqualTo(C.RESULT_END_OF_INPUT);
  }

  @Test
  public void sniffVorbis() throws Exception {
    byte[] data =
        getByteArray(ApplicationProvider.getApplicationContext(), "media/ogg/vorbis_header");
    assertSniff(data, /* expectedResult= */ true);
  }

  @Test
  public void sniffFlac() throws Exception {
    byte[] data =
        getByteArray(ApplicationProvider.getApplicationContext(), "media/ogg/flac_header");
    assertSniff(data, /* expectedResult= */ true);
  }

  @Test
  public void sniffFailsOpusFile() throws Exception {
    byte[] data =
        getByteArray(ApplicationProvider.getApplicationContext(), "media/ogg/opus_header");
    assertSniff(data, /* expectedResult= */ false);
  }

  @Test
  public void sniffFailsInvalidOggHeader() throws Exception {
    byte[] data =
        getByteArray(ApplicationProvider.getApplicationContext(), "media/ogg/invalid_ogg_header");
    assertSniff(data, /* expectedResult= */ false);
  }

  @Test
  public void sniffInvalidHeader() throws Exception {
    byte[] data =
        getByteArray(ApplicationProvider.getApplicationContext(), "media/ogg/invalid_header");
    assertSniff(data, /* expectedResult= */ false);
  }

  @Test
  public void sniffFailsEOF() throws Exception {
    byte[] data = getByteArray(ApplicationProvider.getApplicationContext(), "media/ogg/eof_header");
    assertSniff(data, /* expectedResult= */ false);
  }

  private void assertSniff(byte[] data, boolean expectedResult) throws IOException {
    FakeExtractorInput input =
        new FakeExtractorInput.Builder()
            .setData(data)
            .setSimulateIOErrors(true)
            .setSimulateUnknownLength(true)
            .setSimulatePartialReads(true)
            .build();
    ExtractorAsserts.assertSniff(new OggExtractor(), input, expectedResult);
  }

  @Test
  public void opusWithPictureAndDisableArtwork_omitsArtworkAndPreservesTextMetadata()
      throws Exception {
    byte[] opusStream = buildOpusStreamWithPicture();

    Format defaultFormat = extractFormat(opusStream, new OggExtractor());
    assertThat(defaultFormat.metadata).isNotNull();
    assertThat(defaultFormat.metadata.length()).isEqualTo(2);
    assertThat(defaultFormat.metadata.get(0)).isInstanceOf(VorbisComment.class);
    assertThat(defaultFormat.metadata.get(1)).isInstanceOf(PictureFrame.class);

    Format noArtFormat =
        extractFormat(opusStream, new OggExtractor(OggExtractor.FLAG_DISABLE_ARTWORK_METADATA));
    assertThat(noArtFormat.metadata).isNotNull();
    assertThat(noArtFormat.metadata.length()).isEqualTo(1);
    Metadata.Entry entry = noArtFormat.metadata.get(0);
    assertThat(entry).isInstanceOf(VorbisComment.class);
    VorbisComment comment = (VorbisComment) entry;
    assertThat(comment.key).isEqualTo("TITLE");
    assertThat(comment.value).isEqualTo("Test Song");
  }

  @Test
  public void vorbisWithPictureAndDisableArtwork_omitsArtworkAndPreservesTextMetadata()
      throws Exception {
    byte[] vorbisStream = buildVorbisStreamWithPicture();

    Format defaultFormat = extractFormat(vorbisStream, new OggExtractor());
    assertThat(defaultFormat.metadata).isNotNull();
    assertThat(defaultFormat.metadata.length()).isEqualTo(2);
    assertThat(defaultFormat.metadata.get(0)).isInstanceOf(VorbisComment.class);
    assertThat(defaultFormat.metadata.get(1)).isInstanceOf(PictureFrame.class);

    Format noArtFormat =
        extractFormat(vorbisStream, new OggExtractor(OggExtractor.FLAG_DISABLE_ARTWORK_METADATA));
    assertThat(noArtFormat.metadata).isNotNull();
    assertThat(noArtFormat.metadata.length()).isEqualTo(1);
    Metadata.Entry entry = noArtFormat.metadata.get(0);
    assertThat(entry).isInstanceOf(VorbisComment.class);
    VorbisComment comment = (VorbisComment) entry;
    assertThat(comment.key).isEqualTo("TITLE");
    assertThat(comment.value).isEqualTo("Test Song");
  }

  private static Format extractFormat(byte[] data, OggExtractor extractor) throws IOException {
    FakeExtractorOutput output = new FakeExtractorOutput();
    extractor.init(output);
    FakeExtractorInput input = new FakeExtractorInput.Builder().setData(data).build();
    PositionHolder positionHolder = new PositionHolder();
    while (output.trackOutputs.size() == 0
        || output.trackOutputs.valueAt(0).lastFormat == null) {
      if (extractor.read(input, positionHolder) == Extractor.RESULT_END_OF_INPUT) {
        break;
      }
    }
    return output.trackOutputs.valueAt(0).lastFormat;
  }

  private static byte[] buildOpusStreamWithPicture() throws IOException {
    // 19-byte OpusHead packet (2 channels, 48kHz)
    byte[] opusHead =
        new byte[] {
          'O', 'p', 'u', 's', 'H', 'e', 'a', 'd', 1, 2, 0, 0, (byte) 0x80, (byte) 0xBB, 0, 0, 0, 0, 0
        };
    ByteArrayOutputStream tags = new ByteArrayOutputStream();
    tags.write("OpusTags".getBytes(StandardCharsets.US_ASCII));
    writeVorbisCommentsBody(tags, /* includeFramingBit= */ false);
    byte[] audioPacket = new byte[] {0x00, 0x01, 0x02, 0x03};

    ByteArrayOutputStream ogg = new ByteArrayOutputStream();
    writeSinglePacketOggPage(ogg, opusHead, /* headerType= */ 0x02, /* granule= */ 0, /* seq= */ 0);
    writeSinglePacketOggPage(
        ogg, tags.toByteArray(), /* headerType= */ 0x00, /* granule= */ 0, /* seq= */ 1);
    writeSinglePacketOggPage(
        ogg, audioPacket, /* headerType= */ 0x04, /* granule= */ 960, /* seq= */ 2);
    return ogg.toByteArray();
  }

  private static byte[] buildVorbisStreamWithPicture() throws IOException {
    byte[] idHeader =
        getByteArray(ApplicationProvider.getApplicationContext(), "media/binary/vorbis/id_header");
    byte[] setupHeader =
        getByteArray(
            ApplicationProvider.getApplicationContext(), "media/binary/vorbis/setup_header");
    ByteArrayOutputStream commentPacket = new ByteArrayOutputStream();
    commentPacket.write(0x03);
    commentPacket.write("vorbis".getBytes(StandardCharsets.US_ASCII));
    writeVorbisCommentsBody(commentPacket, /* includeFramingBit= */ true);
    byte[] audioPacket = new byte[] {0x00, 0x00};

    ByteArrayOutputStream ogg = new ByteArrayOutputStream();
    writeSinglePacketOggPage(ogg, idHeader, /* headerType= */ 0x02, /* granule= */ 0, /* seq= */ 0);
    writeSinglePacketOggPage(
        ogg, commentPacket.toByteArray(), /* headerType= */ 0x00, /* granule= */ 0, /* seq= */ 1);
    writeSinglePacketOggPage(
        ogg, setupHeader, /* headerType= */ 0x00, /* granule= */ 0, /* seq= */ 2);
    writeSinglePacketOggPage(
        ogg, audioPacket, /* headerType= */ 0x04, /* granule= */ 512, /* seq= */ 3);
    return ogg.toByteArray();
  }

  private static void writeVorbisCommentsBody(ByteArrayOutputStream out, boolean includeFramingBit)
      throws IOException {
    byte[] vendor = "test".getBytes(StandardCharsets.US_ASCII);
    writeLeInt(out, vendor.length);
    out.write(vendor);
    String[] comments =
        new String[] {
          "TITLE=Test Song", "METADATA_BLOCK_PICTURE=" + buildBase64PictureBlock(),
        };
    writeLeInt(out, comments.length);
    for (String comment : comments) {
      byte[] bytes = comment.getBytes(StandardCharsets.UTF_8);
      writeLeInt(out, bytes.length);
      out.write(bytes);
    }
    if (includeFramingBit) {
      out.write(0x01);
    }
  }

  private static String buildBase64PictureBlock() {
    byte[] mime = "image/jpeg".getBytes(StandardCharsets.US_ASCII);
    byte[] pictureData = new byte[] {1, 2, 3, 4};
    ByteBuffer buf = ByteBuffer.allocate(32 + mime.length + pictureData.length);
    buf.putInt(3); // front cover
    buf.putInt(mime.length);
    buf.put(mime);
    buf.putInt(0); // empty description
    buf.putInt(10); // width
    buf.putInt(10); // height
    buf.putInt(24); // depth
    buf.putInt(0); // colors
    buf.putInt(pictureData.length);
    buf.put(pictureData);
    return Base64.encodeToString(buf.array(), Base64.NO_WRAP);
  }

  private static void writeSinglePacketOggPage(
      ByteArrayOutputStream out, byte[] packet, int headerType, long granule, int seq)
      throws IOException {
    int fullLaces = packet.length / 255;
    int rem = packet.length % 255;
    int segCount = fullLaces + 1;
    out.write('O');
    out.write('g');
    out.write('g');
    out.write('S');
    out.write(0);
    out.write(headerType);
    for (int i = 0; i < 8; i++) {
      out.write((int) ((granule >>> (8 * i)) & 0xFF));
    }
    writeLeInt(out, 1); // stream serial
    writeLeInt(out, seq);
    writeLeInt(out, 0); // crc
    out.write(segCount);
    for (int i = 0; i < fullLaces; i++) {
      out.write(255);
    }
    out.write(rem);
    out.write(packet);
  }

  private static void writeLeInt(ByteArrayOutputStream out, int value) {
    out.write(
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array(), 0, 4);
  }
}
