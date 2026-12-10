/*
   Copyright 2019-2026 Evan Saulpaugh

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
package com.esaulpaugh.headlong.rlp;

import com.esaulpaugh.headlong.TestUtils;
import com.esaulpaugh.headlong.util.Integers;
import com.esaulpaugh.headlong.util.Strings;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ReadOnlyBufferException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.channels.ReadableByteChannel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.nio.channels.ClosedChannelException;

import static com.esaulpaugh.headlong.TestUtils.CustomRunnable;
import static com.esaulpaugh.headlong.TestUtils.assertThrown;
import static com.esaulpaugh.headlong.rlp.RLPDecoder.RLP_LENIENT;
import static com.esaulpaugh.headlong.rlp.RLPDecoder.RLP_STRICT;
import static com.esaulpaugh.headlong.util.Strings.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RLPDecoderTest {

    private static final byte[] LONG_LIST_BYTES = new byte[] {
            (byte) 0xf8, (byte) 148,
            (byte) 0xca, (byte) 0xc9, (byte) 0x80, 0x00, (byte) 0x81, (byte) 0xFF, (byte) 0x81, (byte) 0x90, (byte) 0x81, (byte) 0xb6, (byte) '\u230A',
            (byte) 0xb8, 56, 0x09,(byte)0x80,-1,0,0,0,0,0,0,0,36,74,0,0,0,0,0,0,0,0,0,0, 0,0,0,0,0,0,0,0,0,0, 0,0,0,0,0,0,0,0,0,0, 0,0,0,0,0,0,0,0,0,0, -3, -2, 0, 0,
            (byte) 0xf8, 0x38, 0,0,0,0,0,0,0,0,0,0,36,74,0,0,0,0,0,0,0,0,0,0, 0,0,0,0,0,0,0,0,0,0, 0,0,0,0,0,0,0,0,0,0, 0,0,0,0,0,0,0,0,0,0, 36, 74, 0, 0,
            (byte) 0x84, 'c', 'a', 't', 's',
            (byte) 0x84, 'd', 'o', 'g', 's',
            (byte) 0xca, (byte) 0x84, 92, '\r', '\n', '\f', (byte) 0x84, '\u0009', 'o', 'g', 's',
    };

    @Test
    public void testLenient() throws Throwable {

        final String errPrefix = "deserialized integers with leading zeroes are invalid; index: ";

        Random r = TestUtils.seededRandom();

        final byte[] bytes = TestUtils.randomBytes(10, r);
        while(bytes[2] == 0) {
            bytes[2] = (byte) r.nextInt();
        }

        bytes[0] = bytes[1] = 0;

        TestUtils.assertThrown(IllegalArgumentException.class, errPrefix + "0, len: 10", () -> Integers.getBigInt(bytes, 0, bytes.length, false));

        TestUtils.assertThrown(IllegalArgumentException.class, errPrefix + "1, len: 9", () -> Integers.getBigInt(bytes, 1, bytes.length - 1, false));

        Integers.getBigInt(bytes, 2, bytes.length - 2, false);

        Integers.getBigInt(bytes, 0, bytes.length, true);
        Integers.getBigInt(bytes, 1, bytes.length - 1, true);

        byte[][] vectors = new byte[][] {
                new byte[] { 0 },
                new byte[] { (byte) 0x82, 0, 99 },
                new byte[] { (byte) 0x84, 0, -128, 2, 1 },
                new byte[] { (byte) 0x88, 0, -1, 6, 5, 4, 3, 2, 1 },
                RLPEncoder.string(new byte[] { 0, 0, -50, 90, 12, 4, 13, 21, 89, -120 })
        };

        TestUtils.assertThrown(IllegalArgumentException.class, errPrefix + "0, len: 1", RLP_STRICT.wrap(vectors[0])::asByte);
        TestUtils.assertThrown(IllegalArgumentException.class, errPrefix + "1, len: 2", () -> RLP_STRICT.wrap(vectors[1]).asShort(false));
        TestUtils.assertThrown(IllegalArgumentException.class, errPrefix + "1, len: 4", RLP_STRICT.wrap(vectors[2])::asInt);
        TestUtils.assertThrown(IllegalArgumentException.class, errPrefix + "1, len: 8", RLP_STRICT.wrap(vectors[3])::asLong);
        TestUtils.assertThrown(IllegalArgumentException.class, errPrefix + "1, len: 10", RLP_STRICT.wrapString(vectors[4])::asBigInt);

        assertEquals(0, RLP_STRICT.wrap(vectors[0]).asByte(true));
        assertEquals(99, RLP_STRICT.wrap(vectors[1]).asShort(true));
        assertEquals(8389121, RLP_STRICT.wrap(vectors[2]).asInt(true));
        assertEquals(0xff060504030201L, RLP_STRICT.wrap(vectors[3]).asLong(true));
        assertEquals(new BigInteger("00ce5a0c040d155988", 16), RLP_STRICT.wrapString(vectors[4]).asBigInt(true));
    }

    @Test
    public void zeroAndNegativeRoundTrip() {
        assertEquals(BigInteger.ZERO, RLP_STRICT.wrap(Strings.decode("80")).asBigIntSigned());

        assertEquals(BigInteger.ZERO, RLP_STRICT.wrap(RLPEncoder.string(Strings.EMPTY_BYTE_ARRAY)).asBigIntSigned());
        assertEquals(BigInteger.ZERO, RLP_STRICT.wrap(RLPEncoder.string(Strings.EMPTY_BYTE_ARRAY)).asBigInt());

        final byte[] zeroEnc = RLPEncoder.string(Integers.toBytesUnsigned(BigInteger.ZERO));
        assertEquals(BigInteger.ZERO, RLP_STRICT.wrap(zeroEnc).asBigIntSigned());
        assertEquals(BigInteger.ZERO, RLP_STRICT.wrap(zeroEnc).asBigInt());

        final byte[] negEnc = RLPEncoder.string(new BigInteger("-2").toByteArray()); // 0xfe
        assertEquals(new BigInteger("-2"), RLP_STRICT.wrap(negEnc).asBigIntSigned());
    }

    @Disabled("slow")
    @Test
    public void exhaustiveFuzz() throws InterruptedException, TimeoutException, ExecutionException {

        final long[] valids = new long[256];
        final long[] invalids = new long[256];

        TestUtils.parallelRun(256, 2000L, (int i) -> {
            final byte[] four = new byte[] { (byte) i, 0, 0, 0 };
            System.out.println(i + " -> " + Arrays.toString(four));
            byte one = 0, two = 0, three = 0;
            int valid = 0, invalid = 0;
            boolean gogo = true;
            do {
                four[1] = one++;
                if(one == 0) {
                    four[2] = two++;
                    if(two == 0) {
                        four[3] = three++;
                        if(three == 0) {
                            gogo = false;
                        }
                    }
                }
                try {
                    RLP_STRICT.wrap(four, 0, 4);
                    valid++;
                } catch (IllegalArgumentException iae) {
                    invalid++;
                }
            } while(gogo);
            valids[i] = valid;
            invalids[i] = invalid;
            System.out.println(i + "\tEND " + Strings.encode(four));
        }).run();

        long valid = 0;
        for (long v : valids) {
            valid += v;
        }
        long invalid = 0;
        for (long iv : invalids) {
            invalid += iv;
        }
        String result = valid + " / " + (valid + invalid) + " (" + invalid + " invalid)";
        System.out.println(result);
        assertEquals("2273312768 / 4294967296 (2021654528 invalid)", result);
    }

    @Test
    public void randomFuzz() {
        final Random r = TestUtils.seededRandom();
        fuzzRLP(RLP_STRICT, r, 25_000);
        fuzzRLP(RLP_LENIENT, r, 25_000);
    }

    private static void fuzzRLP(RLPDecoder decoder, Random r, final int n) {
        final byte[] buffer = new byte[56];
        int valid = 0, invalid = 0;
        for (int i = 0; i < n; i++) {
            r.nextBytes(buffer);
            final String first = Strings.encode(buffer[0]);
            try {
                RLPItem item = decoder.wrap(buffer);
                valid++;
                if (item.asBoolean()) {
                    switch (first) {
                    case "c0":
                    case "80":
                    case "00":
                        throw exception(buffer, null);
                    default:
                    }
                } else {
                    switch (first) {
                    case "c0":
                    case "80":
                    case "00":
                        break;
                    default:
                        throw exception(buffer, null);
                    }
                    if (item.asChar(true) != '\u0000') {
                        throw exception(buffer, null);
                    }
                }
            } catch (IllegalArgumentException iae) {
                invalid++;
                switch (first) {
                case "81":
                    if(!decoder.lenient && DataType.isSingleByte(buffer[1])) {
                        break;
                    }
                    throw exception(buffer, iae);
                case "b8": case "b9": case "ba": case "bb": case "bc": case "bd": case "be": case "bf":
                case "f8": case "f9": case "fa": case "fb": case "fc": case "fd": case "fe": case "ff":
                    break;
                default:
                    throw exception(buffer, iae);
                }
            }
        }
        System.out.println("valid: " + valid + " / " + n + " (" + invalid + " invalid) lenient=" + decoder.lenient);
    }

    private static RuntimeException exception(byte[] buffer, Throwable cause) {
        return new RuntimeException(Strings.encode(buffer), cause);
    }

    @Test
    public void testListIterable() throws Throwable {
        assertThrown(ClassCastException.class, () -> RLP_LENIENT.wrapString(LONG_LIST_BYTES));
        final RLPList rlpList = RLP_STRICT.wrapList(LONG_LIST_BYTES);
        assertEquals(DataType.LIST_LONG, rlpList.type());
        assertFalse(rlpList.isString());
        assertTrue(rlpList.isList());

        final List<RLPItem> elements = rlpList.elements();
        assertEquals(DataType.LIST_SHORT, elements.get(0).type());
        assertEquals(DataType.STRING_LONG, elements.get(1).type());
        assertEquals(DataType.LIST_LONG, elements.get(2).type());
        assertEquals(DataType.STRING_SHORT, elements.get(3).type());
        assertEquals(DataType.STRING_SHORT, elements.get(4).type());
        assertEquals(DataType.LIST_SHORT, elements.get(5).type());

        byte[] copy = Arrays.copyOf(LONG_LIST_BYTES, LONG_LIST_BYTES.length);

        copy[copy.length - 11]++;

        RLPList brokenList = RLP_STRICT.wrapList(copy);

        assertThrown(ShortInputException.class, "element @ index 139 exceeds its container: 151 > 150", () -> {
            for(RLPItem item : brokenList) {
                System.out.println(item.asString(Strings.HEX));
            }
        });
    }

    @Test
    public void duplicateString() {
        final RLPString str = RLP_STRICT.wrap(LONG_LIST_BYTES, 13);
        final RLPString dup = str.duplicate();

        assertNotSame(str, dup);
        assertEquals(str, dup);
        assertEquals(str.hashCode(), dup.hashCode());
        assertEquals(str.toString(), dup.toString());
        assertEquals(str.type(), dup.type());

        final RLPItem dup2 = RLP_STRICT.wrapItem(LONG_LIST_BYTES, 13);
        assertNotSame(str, dup2);
        assertEquals(str, dup2);

        assertEquals(0, dup.index);
        assertEquals(str.dataIndex - str.index, dup.dataIndex);
        assertEquals(str.encodingLength(), dup.encodingLength());
        assertEquals(str.dataLength, dup.dataLength);
        assertEquals(str.endIndex - str.index, dup.endIndex);
        assertTrue(str.isString());
        assertFalse(str.isList());

        assertArrayEquals(str.encoding(), dup.encoding());
        assertArrayEquals(str.data(), dup.data());
    }

    @Test
    public void duplicateList() {
        byte[] buffer = new byte[7 + LONG_LIST_BYTES.length];
        System.arraycopy(LONG_LIST_BYTES, 0, buffer, 7, LONG_LIST_BYTES.length);
        RLPList list = RLP_STRICT.wrapList(buffer, 7);
        RLPList dup = list.duplicate();

        assertEquals(list, dup);
        assertEquals(list.hashCode(), dup.hashCode());
        assertEquals(list.toString(), dup.toString());
        assertEquals(list.type(), dup.type());

        assertEquals(0, dup.index);
        assertEquals(list.dataIndex - list.index, dup.dataIndex);
        assertEquals(list.encodingLength(), dup.encodingLength());
        assertEquals(list.dataLength, dup.dataLength);
        assertEquals(LONG_LIST_BYTES.length, dup.endIndex);
        assertFalse(list.isString());
        assertTrue(list.isList());

        assertArrayEquals(list.encoding(), dup.encoding());
        assertArrayEquals(list.data(), dup.data());
        assertArrayEquals(list.elements().toArray(RLPItem.EMPTY_ARRAY), dup.elements().toArray(RLPItem.EMPTY_ARRAY));
    }

    @Test
    public void strictAndLenient() throws Throwable {
        byte[] invalidAf = new byte[] {
                (byte)0xc8, (byte)0x80, 0, (byte)0x81, (byte) 0xAA, (byte)0x81, (byte)'\u0080', (byte)0x81, '\u007f', (byte)'\u230A'
        };

        RLPList list = RLP_STRICT.wrapList(invalidAf);

        TestUtils.assertThrown(
                IllegalArgumentException.class,
                "invalid rlp for single byte @ 7",
                () -> list.elements(RLP_STRICT)
        );

        list.elements(RLP_LENIENT);
    }

    @Test
    public void list() {
        RLPList rlpList = RLP_STRICT.wrapList(LONG_LIST_BYTES);
        List<RLPItem> actualList = rlpList.elements(RLP_STRICT);

        assertEquals(148, rlpList.dataLength);
        assertEquals(6, actualList.size());
        assertEquals(10, actualList.get(0).dataLength);
    }

    @Disabled("can cause OutOfMemoryError")
    @Test
    public void hugeStrings() {
        int lol;
        byte[] buffer;
        RLPString huge;
        String data;

        long[] dataLengths = new long[] {
                255,
                Short.MAX_VALUE,
                Short.MAX_VALUE * 50,
                Short.MAX_VALUE * 1000,
                (long) (Integer.MAX_VALUE * 0.921) // lower this if you can't increase heap
        };
        for (long dataLen : dataLengths) {
            lol = Integers.len(dataLen);
            buffer = new byte[1 + lol + (int) dataLen];
            buffer[0] = (byte) (0xb7 + lol);
            Integers.putLong(dataLen, buffer, 1);
            huge = RLP_STRICT.wrapString(buffer);
            data = huge.asString(UTF_8);
            System.out.println(dataLen);
            assertEquals(dataLen, data.length());
        }
    }

    @Disabled("can cause OutOfMemoryError")
    @Test
    public void hugeListsHighMem() {

//        System.out.println(Runtime.getRuntime().maxMemory());
//        MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
//        System.out.println(memoryBean.getHeapMemoryUsage().getMax());

        int lol;
        byte[] buffer;
        RLPList huge;
        int i;

        long[] dataLengths = new long[] {
                255,
                Short.MAX_VALUE,
                Short.MAX_VALUE * 50,
                Short.MAX_VALUE * 1000,
                Integer.MAX_VALUE - 13 // max safe array size is MAX_VALUE - 8; need 5 bytes for prefix
        }; // 257 * 8,355,967 = Integer.MAX_VALUE - 13 - 115

        final int elementDataLen = 37; // increase item size if can't increase heap
        final byte elementLeadByte = (byte) (0x80 + elementDataLen);// (byte) (0xb7 + 1); // (byte) (0xf7 + 1)
        final int elementEncodedLen = elementDataLen + 1;

        for (long dataLen : dataLengths) {
            System.out.println("dataLen = " + dataLen);
            lol = Integers.len(dataLen);
            System.out.println("length of length = " + lol);
            buffer = new byte[1 + lol + (int) dataLen];
            buffer[0] = (byte) (0xf7 + lol);
            Integers.putLong(dataLen, buffer, 1);
            i = 1 + lol;
            int size = 0;
            final int lim = buffer.length - elementEncodedLen;
            while(i < lim) {
                buffer[i] = elementLeadByte;
//                Integers.putLong(elementDataLen, buffer, i + 1);
                size++;
                i += elementEncodedLen;
            }
            size += buffer.length - i;
            huge = RLP_STRICT.wrapList(buffer);
            ArrayList<RLPItem> elements = new ArrayList<>(size);
            huge.elements(RLP_STRICT, elements);
            System.out.println("trailing single byte items = " + (buffer.length - i));
            System.out.println("list size = " + size);
            assertEquals(size, elements.size());
        }
    }

    @Test
    public void hugeListsLowMem() {

        long[] dataLengths = new long[] {
                56,
                1L << 8,
                1L << 16,
                1L << 24
        };

        for (int k = 0; k < dataLengths.length; k++) {
            long dataLen = dataLengths[k];
            int lol = Integers.len(dataLen);
            System.out.print("length of length == " + (k + 1) + ", ");
            assertEquals(k + 1, lol);
            byte[] buffer = new byte[1 + lol + (int) dataLen];
            Arrays.fill(buffer, (byte) 0x09);
            buffer[0] = (byte) (0xf7 + lol);
            Integers.putLong(dataLen, buffer, 1);

            RLPList huge = RLP_STRICT.wrapList(buffer);

            int count = 0;
            int i = huge.dataIndex;
            final int end = huge.endIndex;
            while(i < end) {
                i = RLP_STRICT.wrap(buffer, i).endIndex;
                count++;
            }
            System.out.println("dataLen " + dataLen + " == " + count);
            assertEquals(dataLen, count);
        }
    }

    @Test
    public void exceedsContainerShort() throws Throwable {

        byte[] a0 = new byte[] { (byte) 0x81 };
        byte[] a1 = new byte[] { (byte) 0xc1 };

        assertThrown(ShortInputException.class, "@ index 0", wrapLenient(a0));
        assertThrown(ShortInputException.class, "@ index 0", wrapLenient(a1));

        byte[] b0 = new byte[] { (byte) 0xc1, (byte) 0x81 };
        byte[] b1 = new byte[] { (byte) 0xc1, (byte) 0xc1 };

        assertThrown(ShortInputException.class, "@ index 1", decodeList(b0));
        assertThrown(ShortInputException.class, "@ index 1", decodeList(b1));

        byte[] c0 = new byte[] { (byte) 0xc1, (byte) 0x81, (byte) 0x00 };
        byte[] c1 = new byte[] { (byte) 0xc1, (byte) 0xc1, (byte) 0x00 };

        assertThrown(IllegalArgumentException.class, "@ index 1", decodeList(c0));
        assertThrown(IllegalArgumentException.class, "@ index 1", decodeList(c1));
    }

    @Test
    public void exceedsContainerLong() throws Throwable {

        byte[] a0 = new byte[57]; a0[0] = (byte) 0xb8; a0[1] = 56;
        byte[] a1 = new byte[57]; a1[0] = (byte) 0xf8; a1[1] = 56;

        assertThrown(ShortInputException.class, "@ index 0", wrapLenient(a0));
        assertThrown(ShortInputException.class, "@ index 0", wrapLenient(a1));

        byte[] b0 = new byte[58]; b0[0] = (byte) 0xf8; b0[1] = 56; b0[57] = (byte) 0x81;
        byte[] b1 = new byte[58]; b1[0] = (byte) 0xf8; b1[1] = 56; b1[56] = (byte) 0xc2;

        assertThrown(ShortInputException.class, "@ index 57", decodeList(b0));
        assertThrown(ShortInputException.class, "@ index 56", decodeList(b1));

        byte[] c0 = new byte[59]; c0[0] = (byte) 0xf8; c0[1] = 56; c0[57] = (byte) 0x81;
        byte[] c1 = new byte[59]; c1[0] = (byte) 0xf8; c1[1] = 56; c1[56] = (byte) 0xc2;

        assertThrown(IllegalArgumentException.class, "@ index 57", decodeList(c0));
        assertThrown(IllegalArgumentException.class, "@ index 56", decodeList(c1));
    }

    @Test
    public void booleans() {
        assertFalse(RLP_STRICT.wrapBits(0xc0).asBoolean());
        assertFalse(RLP_STRICT.wrapBits(0x80).asBoolean());
        assertFalse(RLP_STRICT.wrapBits(0x00).asBoolean());

        assertTrue(RLP_LENIENT.wrap(new byte[] { (byte) 0x81, (byte) 0x00 }).asBoolean());
        assertTrue(RLP_LENIENT.wrap(new byte[] { (byte) 0x81, (byte) 0x01 }).asBoolean());

        assertTrue(RLP_STRICT.wrap(new byte[] { (byte) 0x81, (byte) 0x80 }).asBoolean());

        assertTrue(RLP_STRICT.wrapBits(0x01).asBoolean());

        assertTrue(RLP_STRICT.wrapBits(0x79).asBoolean());
    }

    private static final byte[] RLP_ZERO_BYTE = new byte[1];

    @Test
    public void chars() throws Throwable {
        byte[][] burma17 = new byte[256][];
        burma17[0] = RLPDecoderTest.RLP_ZERO_BYTE;
        for (int i = 1; i < burma17.length; i++) {
            burma17[i] = RLPEncoder.string(Integers.toBytes(i));
        }

        final BitSet seen = new BitSet(256);
        final BitSet sizeTwo = new BitSet(256);
        for (byte[] bytes : burma17) {
            RLPItem item = RLP_STRICT.wrap(bytes);
            int c = item.asInt(true);
            if (c < 0) throw new AssertionError();
            if (seen.get(c)) {
                throw new RuntimeException(item.toString());
            }
            seen.set(c);
            if(bytes.length != 1) {
                sizeTwo.set(c);
            }
        }
        assertEquals(256, seen.cardinality());
        assertEquals(128, sizeTwo.cardinality());

        long[] values = {
                0x00, 0x01, 0x7F, 0x80, 0x8100L, 0x817FL, 0x820009L, 0x820102L, 0x8200FFL, 0xc0, 0xc100L, 0xc17FL, 0x820004L
        };
        char[] expected = {
                '\0', '\u0001', '\u007F', '\0', '\0', '\u007F', '\t', '\u0102', '\u00FF', '\0', '\0', '\u007F', '\04'
        };
        for (int i = 0; i < values.length; i++) {
            RLPItem item = RLP_LENIENT.wrapBits(values[i]);
            boolean leadingZero = item.dataLength > 0 && item.data()[0] == 0;
            assertEquals(expected[i], item.asChar(leadingZero), "index " + i);
        }

        assertThrown(IllegalArgumentException.class, "len is out of range: 3", () -> RLP_STRICT.wrapBits(0x83000000L).asChar(true));
    }

    @Test
    public void collect() {

        Set<Object> objectSet = new HashSet<>();
        int numAdded = collectUntil(LONG_LIST_BYTES, 0, LONG_LIST_BYTES.length, objectSet);
        assertEquals(1, numAdded);
        assertEquals(1, objectSet.size());

        assertEquals(1, RLPDecoder.stream(RLP_STRICT.sequenceIterator(LONG_LIST_BYTES))
                .collect(Collectors.toSet()).size());

        byte[] rlp = new byte[9];
        for (int i = 0; i < rlp.length; i++) {
            rlp[i] = (byte) i;
        }
        Set<RLPItem> hashSet = new HashSet<>();
        collectN(rlp, 0, 5, hashSet);
        assertEquals(5, hashSet.size());
        for (int i = 0; i < 5; i++) {
            assertTrue(hashSet.contains(RLP_STRICT.wrapBits(i)));
        }

        hashSet = new HashSet<>();
        int n = collectUntil(rlp, 0, 7, hashSet);
        assertEquals(7, n);
        assertEquals(7, hashSet.size());
        for (int i = 0; i < 7; i++) {
            assertTrue(hashSet.contains(RLP_STRICT.wrapBits(i)));
        }

        hashSet = new HashSet<>();
        collectN(rlp, 4, 3, hashSet);
        assertEquals(3, hashSet.size());
        for (int i = 4; i < 7; i++) {
            assertTrue(hashSet.contains(RLP_STRICT.wrapBits(i)));
        }

        hashSet = new HashSet<>();
        n = collectUntil(rlp, 1, 6, hashSet);
        assertEquals(5, n);
        assertEquals(5, hashSet.size());
        for (int i = 1; i < 6; i++) {
            assertTrue(hashSet.contains(RLP_STRICT.wrapBits(i)));
        }

        hashSet = new HashSet<>();
        n = collectAll(rlp, 0, hashSet);
        assertEquals(9, n);
        for (int i = 0; i < 9; i++) {
            assertTrue(hashSet.contains(RLP_STRICT.wrapBits(i)));
        }

        List<RLPItem> list = collectN(rlp, 4);
        assertEquals(4, list.size());
        for (int i = 0; i < 4; i++) {
            assertEquals(list.get(i), RLP_STRICT.wrapBits(i));
        }

        list = collectN(rlp, 1, 3);
        assertEquals(3, list.size());
        for (int i = 0; i < 3; i++) {
            assertEquals(list.get(i), RLP_STRICT.wrapBits(i + 1));
        }

        list = collectAll(rlp, 1);
        assertEquals(8, list.size());

        list = collectUntil(rlp, 3);
        assertEquals(3, list.size());

        list = collectUntil(rlp, 2, 8);
        assertEquals(6, list.size());
        for (int i = 0; i < 6; i++) {
            assertEquals(list.get(i), RLP_STRICT.wrapBits(i + 2));
        }
    }

    @Test
    public void negativeDataLen() throws Throwable {
        byte[] alpha = new byte[] {
                (byte) 0xbf,
                (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF };

        assertThrown(IllegalArgumentException.class, "found: -1", wrapLenient(alpha));

        byte[] beta = new byte[] {
                (byte) 0xbf,
                (byte) 0x80, 0, 0, 0, 0, 0, 0, 0 };

        assertThrown(IllegalArgumentException.class, "found: -9223372036854775808", wrapLenient(beta));
    }

    private static CustomRunnable wrapLenient(final byte[] rlp) {
        return () -> RLP_LENIENT.wrap(rlp, 0);
    }

    private static CustomRunnable decodeList(final byte[] rlp) {
        return () -> RLP_LENIENT.wrapList(rlp, 0).elements(RLP_STRICT);
    }

    @Test
    public void iterators() throws Throwable {
        byte[] a = new byte[] { 1 };
        byte[] b = new byte[] { 2 };
        byte[] c = new byte[0];

        byte[] list = new byte[6];
        final int nextIdx = RLPEncoder.putList(Arrays.asList(a, b, c), list, 1);
        assertEquals(5, nextIdx);
        assertEquals(0, list[0]);
        assertEquals(0, list[nextIdx]);

        Iterator<RLPItem> listIter = RLP_STRICT.listIterator(list, 1);

        for (RLPItem item : RLP_STRICT.wrapList(list, 1)) {
            assertNotNull(item);
        }

        assertTrue(listIter.hasNext());
        assertArrayEquals(a, listIter.next().asBytes());
        assertTrue(listIter.hasNext());
        assertArrayEquals(b, listIter.next().asBytes());
        assertTrue(listIter.hasNext());
        assertArrayEquals(c, listIter.next().asBytes());

        assertFalse(listIter.hasNext());
        assertThrown(NoSuchElementException.class, listIter::next);

        byte[] sequence = RLPEncoder.sequence(c, a, b);
        Iterator<RLPItem> seqIter = RLP_STRICT.sequenceIterator(sequence);

        assertTrue(seqIter.hasNext());
        assertArrayEquals(c, seqIter.next().asBytes());
        assertTrue(seqIter.hasNext());
        assertArrayEquals(a, seqIter.next().asBytes());
        assertTrue(seqIter.hasNext());
        assertArrayEquals(b, seqIter.next().asBytes());

        assertFalse(seqIter.hasNext());
        assertThrown(NoSuchElementException.class, seqIter::next);
    }

    @Test
    public void testStreaming() {
        List<RLPItem> collection = RLPDecoder.stream(RLP_STRICT.sequenceIterator(RLPStreamTest.RLP_BYTES))
                .collect(Collectors.toList());

        String joined = collection.stream()
                .filter(RLPItem::isList)
                .peek(System.out::println)
                .map(RLPItem::asRLPList)
                .map(RLPList::elements)
                .flatMap(List::stream)
                .filter(item -> item.dataLength <= Long.BYTES)
//                .map(RLPItem::asLong)
                .map(item -> item.asLong(true))
                .filter(item -> item > 0)
                .map(Math::sqrt)
                .map(String::valueOf)
                .collect(Collectors.joining("\n"));

        System.out.println(joined);
    }

    @Test
    public void testExport() {
        RLPList list = RLP_STRICT.wrapList(LONG_LIST_BYTES);

        byte[] buffer = new byte[list.encodingLength()];
        int idx = list.copy(buffer, 0);
        assertEquals(list.encodingLength(), idx);
        assertArrayEquals(buffer, list.encoding());

        buffer = new byte[list.dataLength];
        idx = list.copyData(buffer, 0);
        assertEquals(list.dataLength, idx);
        assertArrayEquals(buffer, list.data());
    }

    public static List<RLPItem> collectAll(byte[] encodings) {
        return collectAll(encodings, 0);
    }

    public static List<RLPItem> collectAll(byte[] encodings, int index) {
        return collectUntil(encodings, index, encodings.length);
    }

    public static List<RLPItem> collectUntil(byte[] encodings, int endIndex) {
        return collectUntil(encodings, 0, endIndex);
    }

    public static List<RLPItem> collectUntil(byte[] encodings, int index, int endIndex) {
        ArrayList<RLPItem> dest = new ArrayList<>();
        collectUntil(encodings, index, endIndex, dest);
        return dest;
    }

    public static List<RLPItem> collectN(byte[] encodings, int n) {
        return collectN(encodings, 0, n);
    }

    public static List<RLPItem> collectN(byte[] encodings, int index, int n) {
        return RLPDecoder.stream(RLP_STRICT.sequenceIterator(encodings, index))
                .limit(n)
                .collect(Collectors.toList());
    }

    public static int collectAll(byte[] encodings, int index, Collection<? super RLPItem> dest) {
        return collectUntil(encodings, index, encodings.length, dest);
    }

    public static int collectUntil(byte[] encodings, int index, int endIndex, Collection<? super RLPItem> dest) {
        return collect(RLP_STRICT, encodings, index, (count, idx) -> idx < endIndex, dest);
    }

    public static void collectN(byte[] encodings, int index, int n, Collection<? super RLPItem> dest) {
        RLPDecoder.stream(RLP_STRICT.sequenceIterator(encodings, index))
                .limit(n)
                .forEach(dest::add);
    }

    @FunctionalInterface
    public interface BiIntPredicate {
        boolean test(int count, int index);
    }

    /**
     * For gathering sequential items into a collection.
     *
     * @param buffer the buffer containing the encodings
     * @param index the index into the buffer of the first encoding
     * @param predicate the condition under which an item is to be added to the collection
     * @param collection    the collection to which the items will be added
     * @return  the number of items added
     */
    public static int collect(RLPDecoder decoder, byte[] buffer, int index, BiIntPredicate predicate, Collection<? super RLPItem> collection) {
        int count = 0;
        while (predicate.test(count, index)) {
            RLPItem item = decoder.wrap(buffer, index);
            collection.add(item);
            count++;
            index = item.endIndex;
        }
        return count;
    }

    @Test
    public void testExports() {
        RLPItem item = RLP_STRICT.wrapString(new byte[] { (byte)0x83,1,3,5 });
        final byte[] out = new byte[] { 0,0,0,0,0 };
        assertEquals(1 + item.dataLength, item.copyData(out, 1));
        assertArrayEquals(new byte[] {0,1,3,5,0}, out);

        assertEquals(1 + item.encodingLength(), item.copy(out, 1));
        assertArrayEquals(new byte[] {0,(byte)0x83,1,3,5}, out);

        final byte[] in2 = new byte[] { 0, 0, (byte) 0xc5, 0, 1, 2, 3, (byte) 0xc0 };
        item = RLP_STRICT.wrapList(in2, 2);

        assertEquals(item.dataLength, item.copyData(out, 0));
        assertArrayEquals(new byte[] { 0, 1, 2, 3, (byte) 0xc0 }, out);

        final byte[] out2 = new byte[6];
        assertEquals(item.encodingLength(), item.copy(out2, 0));
        assertArrayEquals(new byte[] { (byte) 0xc5, 0, 1, 2, 3, (byte) 0xc0 }, out2);

        final byte[] longString = new byte[58];
        longString[0] = (byte) 0xb8;
        longString[1] = 56;
        longString[50] = 10;
        longString[57] = -3;

        final byte[] out3 = new byte[60];
        assertEquals(2 + longString.length, RLP_STRICT.wrap(longString).copy(out3, 2));
        final byte[] expected = new byte[60];
        expected[2] = (byte) 0xb8;
        expected[3] = 56;
        expected[52] = 10;
        expected[59] = -3;
        assertArrayEquals(expected, out3);
    }

    @Test
    public void testExports2() throws Throwable {

        RLPItem item = RLP_STRICT.wrapString(new byte[] { (byte)0x83,1,3,5 });
        final RLPItem finalItem = item;

        assertThrown(BufferOverflowException.class, () -> {
            ByteBuffer small = ByteBuffer.allocate(1);
            finalItem.copy(small);
        });

        assertThrown(BufferOverflowException.class, () -> {
            ByteBuffer small = ByteBuffer.allocate(1);
            finalItem.copyData(small);
        });

        final ByteBuffer out = ByteBuffer.allocate(5);
        out.position(1);
        item.copyData(out);
        assertEquals(1 + item.dataLength, out.position());
        assertArrayEquals(new byte[] {0,1,3,5,0}, out.array());

        out.position(1);
        item.copy(out);
        assertEquals(1 + item.encodingLength(), out.position());
        assertArrayEquals(new byte[] {0,(byte)0x83,1,3,5}, out.array());

        final byte[] in2 = new byte[] { 0, 0, (byte) 0xc5, 0, 1, 2, 3, (byte) 0xc0 };
        item = RLP_STRICT.wrapList(in2, 2);

        out.position(0);
        item.copyData(out);
        assertEquals(item.dataLength, out.position());
        assertArrayEquals(new byte[] { 0, 1, 2, 3, (byte) 0xc0 }, out.array());

        final byte[] out2 = new byte[6];
        assertEquals(item.encodingLength(), item.copy(out2, 0));
        assertArrayEquals(new byte[] { (byte) 0xc5, 0, 1, 2, 3, (byte) 0xc0 }, out2);

        final byte[] longString = new byte[58];
        longString[0] = (byte) 0xb8;
        longString[1] = 56;
        longString[50] = 10;
        longString[57] = -3;

        final byte[] out3 = new byte[60];
        assertEquals(2 + longString.length, RLP_STRICT.wrap(longString).copy(out3, 2));
        final byte[] expected = new byte[60];
        expected[2] = (byte) 0xb8;
        expected[3] = 56;
        expected[52] = 10;
        expected[59] = -3;
        assertArrayEquals(expected, out3);
    }

    @Test
    public void testOverflow() throws Throwable {
        byte[] bytes = new byte[] { (byte) 0xbf,
                (byte) 0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff,
                (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff,
        };
        assertThrown(
                IllegalArgumentException.class,
                "length is too great: 9223372036854775807",
                () -> RLP_STRICT.wrap(bytes)
        );
        bytes[0] = (byte) 0xff;
        assertThrown(
                IllegalArgumentException.class,
                "length is too great: 9223372036854775807",
                () -> RLP_STRICT.wrap(bytes)
        );
    }

    @Test
    public void testCasts() throws Throwable {
        final RLPItem item0 = RLP_STRICT.wrapBits(0x7f);
        final RLPString str = item0.asRLPString();
        assertThrown(ClassCastException.class, "RLPString", str::asRLPList);

        final RLPItem item1 = RLP_STRICT.wrapBits(0xc0);
        final RLPList list = item1.asRLPList();
        assertThrown(ClassCastException.class, "RLPList", item1::asRLPString);

        assertInstanceOf(RLPString.class, str);
        assertInstanceOf(RLPList.class, list);

        RLPList list2 = RLP_STRICT.wrapBits(0xc786010203040506L);
        assertEquals(1, list2.elements().size());
        assertEquals(RLP_STRICT.wrapBits(0x86010203040506L), list2.iterator().next());
    }

    @Test
    public void testIteratorRemove() throws Throwable {
        assertThrown(UnsupportedOperationException.class, "remove", () -> RLP_STRICT.sequenceIterator(new byte[1]).remove());
        assertThrown(UnsupportedOperationException.class, "remove", () -> RLP_STRICT.listIterator(Strings.decode("c0")).remove());
    }

    @Test
    public void testFileChannel() throws IOException {
        final String resource = "tests/headlong/tests/abi.json";
        try (FileChannel fileChannel = TestUtils.getFileResourceChannel(resource)) {
            assertNotNull(fileChannel);
            read103(fileChannel);
        }

        try (FileChannel fileChannel = TestUtils.getFileResourceChannel(resource)) {
            assertNotNull(fileChannel);
            read103(Channels.newChannel(Channels.newInputStream(fileChannel)));
        }
    }

    private static void read103(ReadableByteChannel channel) {
        Iterator<RLPItem> iter = RLP_STRICT.sequenceIterator(channel);
        int count = 0;
        for (RLPItem it : (Iterable<? extends RLPItem>) () -> iter) {
            assertEquals(1, it.encodingLength());
            count++;
        }
        assertEquals(103, count);
        assertFalse(iter.hasNext());
    }

    @Test
    public void testPartialWaitsThrows() throws Throwable {
        CustomChannel channel = new CustomChannel();

        // Start a partial item
        channel.setAvailableBytes(new byte[] { (byte)0x83 });

        // long timeout
        final Iterator<RLPItem> iterator = RLP_STRICT.sequenceIterator(channel, null, 8192, 12_000_000L, false);

        // Start in a thread to avoid blocking the test
        AtomicBoolean itemAvailable = new AtomicBoolean(false);
        Thread t = new Thread(() -> itemAvailable.set(iterator.hasNext()));
        t.start();

        // Let it read and start waiting
        Thread.sleep(2);

        // Finish the item
        channel.addMoreBytes(new byte[3]);

        t.join(800);
        assertFalse(t.isAlive());

        assertTrue(itemAvailable.get());
        assertTrue(iterator.hasNext());
        assertTrue(iterator.hasNext());
        assertEquals(RLP_STRICT.wrapBits(0x83000000L), iterator.next());

        assertFalse(iterator.hasNext());

        channel.addMoreBytes(new byte[] { (byte)0x81 });

        // Partial item + timeout -> throws EOF
        assertThrown(UncheckedIOException.class, "partial undecoded item and maxDelayNanos exceeded: 12000000", iterator::hasNext);

        // channel EOF: -1
        channel.close();

        // Partial item + channel EOF -> throws EOF
        assertThrown(UncheckedIOException.class, "stream ended mid-item", iterator::hasNext);
    }

    @Test
    public void testNonBlockingBehavior() {
        CustomChannel channel = new CustomChannel();
        Iterator<RLPItem> iterator = RLP_STRICT.sequenceIterator(channel);
        assertFalse(iterator.hasNext());

        channel.setAvailableBytes(new byte[0]);
        assertFalse(iterator.hasNext());

        channel.setAvailableBytes(new byte[] { (byte)0xc1 });

        channel.addMoreBytes(new byte[] { (byte)0xff });
        assertTrue(iterator.hasNext());
        assertTrue(iterator.hasNext());

        assertEquals(RLP_STRICT.wrapBits(0xc1ff), iterator.next());

        assertFalse(iterator.hasNext());
        channel.close();
        assertFalse(iterator.hasNext());
    }

    @Test
    public void testNoCorruptionAfterResize() {
        final byte[] original = new byte[] { (byte)0x81, (byte)0xff, (byte)0xc1, (byte)0xc0 };
        final byte[] initialBuffer = new byte[original.length / 2];

        testForMemoryCorruption(Channels.newChannel(new ByteArrayInputStream(original)), initialBuffer, original);
    }

    @Test
    public void testShortInputResizeCorruption() {
        final byte[] original = new byte[] { (byte)0x81, (byte)0xff, (byte)0xc1, (byte)0xc0 };
        final byte[] initialBuffer = new byte[3];

        testForMemoryCorruption(Channels.newChannel(new ByteArrayInputStream(original)), initialBuffer, original);
    }

    private static void testForMemoryCorruption(ReadableByteChannel reader, byte[] initialBuffer, byte[] data) {
        final Iterator<RLPItem> iter = RLP_STRICT.sequenceIterator(
                reader,
                initialBuffer,
                initialBuffer.length,
                50L,
                false
        );

        final List<RLPItem> items = new ArrayList<>();
        while (iter.hasNext()) {
            items.add(iter.next());
        }

        int offset = 0;
        for (RLPItem item : items) {
            for (byte b : item.encoding()) {
                assertEquals(data[offset++], b, "RLPItem memory corruption");
            }
        }
    }

    @Test
    public void testSizeLimit() throws Throwable {
        final Random r = TestUtils.seededRandom();
        final CustomChannel channel = new CustomChannel();
        for (int i = 0; i < 150; i++) {
            final byte[] initialBuffer = new byte[1 + r.nextInt(20)];
            r.nextBytes(initialBuffer);

            final byte[] string = RLPEncoder.string(new byte[initialBuffer.length + 1 + r.nextInt(8200)]);

            final int shortfall = 1 + r.nextInt(8);
            final int maxResize = Math.max(0, string.length - shortfall);

            channel.setAvailableBytes(string);
            Iterator<RLPItem> iter = RLP_STRICT.sequenceIterator(channel, initialBuffer, maxResize, 200_000L, false);
            final String zeroMsg    = "buffer exhausted; resize would be of size zero";
            final String nonZeroMsg = "resize would exceed limit: " + string.length + " > " + maxResize;
            final String msg = maxResize == 0 ? zeroMsg : nonZeroMsg;
            assertThrown(UncheckedIOException.class, msg, iter::hasNext);
            assertThrown(UncheckedIOException.class, msg, iter::next);

            channel.setAvailableBytes(string);
            iter = RLP_STRICT.sequenceIterator(channel, initialBuffer, string.length, 200_000L, false);
            assertNotNull(iter.next());
        }
    }

    @Test
    public void testEdgeCases() throws Throwable {
        final CustomChannel channel = new CustomChannel();

        assertThrown(IllegalArgumentException.class, "negative maxBufferResize: -1",
                () -> RLP_STRICT.sequenceIterator(channel, new byte[4], -1, 200_000L, false));

        channel.setAvailableBytes(RLPEncoder.string(new byte[10]));
        Iterator<RLPItem> iter = RLP_STRICT.sequenceIterator(channel, new byte[0], 0, 200_000L, false);
        assertThrown(UncheckedIOException.class, "buffer exhausted; resize would be of size zero", iter::hasNext);

        iter = RLP_STRICT.sequenceIterator(channel, new byte[0], 1, 20_000L, false);
        assertThrown(UncheckedIOException.class, "resize would exceed limit: 11 > 1", iter::hasNext);
    }

    private static byte[] rlpList(Random r) {
        int n = r.nextInt(24);
        byte[][] items = new byte[n][];
        for (int i = 0; i < n; i++) {
            items[i] = rlpString(320, r);
        }
        return RLPEncoder.list((Object[])items);
    }

    private static byte[] rlpString(int maxLen, Random r) {
        byte[] raw = new byte[2 + r.nextInt(maxLen - 1)];
        r.nextBytes(raw);
        return RLPEncoder.string(raw);
    }

    @Test
    public void testPartialReads() {
        final Random r = TestUtils.seededRandom();
        final int n = 320;
        final ByteBuffer bb = ByteBuffer.allocate(100 * 16384);
        for (int z = 0; z < 3; z++) {
            for (int i = 0; i < n; i++) {
                final byte[] item = r.nextBoolean()
                        ? rlpList(r)
                        : rlpString(9000, r);
                bb.put(item);
            }

            byte[] copy = new byte[bb.position()];
            bb.rewind();
            bb.get(copy);
            bb.rewind();

            CustomChannel channel = new CustomChannel(128 + r.nextInt(10_000));
            channel.setAvailableBytes(copy);

            Iterator<RLPItem> a = RLP_STRICT.sequenceIterator(Arrays.copyOf(copy, copy.length));
            Iterator<RLPItem> b = RLP_STRICT.sequenceIterator(new ByteArrayInputStream(Arrays.copyOf(copy, copy.length)));

            Iterator<RLPItem> channelIter = RLP_STRICT.sequenceIterator(channel); // Channels.newChannel(new ByteArrayInputStream(copy))
            int count = 0;
            for (RLPItem item : (Iterable<? extends RLPItem>) () -> channelIter) {
                assertEquals(a.next(), item);
                assertEquals(b.next(), item);
                count++;
                if (count == n / 2) break;
            }
            final int extra = r.nextInt(50);
            channel.addMoreBytes(new byte[extra]);
            int remainder = n - n / 2;
            for (int i = 0; i < remainder; i++) {
                RLPItem item = channelIter.next();
                assertEquals(a.next(), item);
                assertEquals(b.next(), item);
                count++;
            }
            assertEquals(n, count);

            for (int i = 0; i < extra; i++) {
                assertEquals('\0', channelIter.next().asChar(true));
            }
            assertFalse(channelIter.hasNext());
            channel.setShouldReturnZero(true);
            assertFalse(channelIter.hasNext());
        }
    }

    @Test
    public void testEmptyChannel() {
        Iterator<RLPItem> iterator = RLP_STRICT.sequenceIterator(new CustomChannel());
        assertFalse(iterator.hasNext());
    }

    @Test
    public void testChannelFromInputStream() {
        byte[] rlpData = rlpString(50, TestUtils.seededRandom());

        Iterator<RLPItem> iterator = RLP_STRICT.sequenceIterator(Channels.newChannel(new ByteArrayInputStream(rlpData)));
        assertTrue(iterator.hasNext());
        assertEquals(rlpData.length, iterator.next().encodingLength());
        assertFalse(iterator.hasNext());
    }

    static final class CustomChannel implements ReadableByteChannel {

        private final Deque<byte[]> data = new ArrayDeque<>();
        private long len = 0L;
        private final int maxRead;
        private int pos = 0;

        public CustomChannel() {
            this.maxRead = Integer.MAX_VALUE;
        }

        public CustomChannel(int maxRead) {
            this.maxRead = maxRead;
        }

        private final AtomicBoolean open = new AtomicBoolean(true);
        private final AtomicBoolean shouldReturnZero = new AtomicBoolean(false); // Simulate no data available

        public synchronized void setAvailableBytes(byte[] bytes) {
            data.clear();
            data.add(bytes);
            pos = 0;
            len = bytes.length;
        }

        public synchronized void addMoreBytes(byte[] bytes) {
            data.add(bytes);
            len += bytes.length;
        }

        public void setShouldReturnZero(boolean value) {
            shouldReturnZero.set(value);
        }

        @Override
        public synchronized int read(ByteBuffer dst) throws ClosedChannelException {
            if (!open.get()) {
//                return -1;
                throw new ClosedChannelException();
            }
            if (shouldReturnZero.get() || data.isEmpty()) return 0;

            final long available = len - pos;
            int bytesToRead = (int)Math.min(Math.min(dst.remaining(), available), maxRead);
            final int totalRead = bytesToRead;

            while (bytesToRead > 0) {
                byte[] e = data.getFirst();
                if (e.length > 0) {
                    final int effectiveLen = e.length - pos;
                    if (bytesToRead < effectiveLen) {
                        dst.put(e, pos, bytesToRead);
                        pos += bytesToRead;
                        bytesToRead = 0;
                        break;
                    }
                    dst.put(e, pos, effectiveLen);
                    bytesToRead -= effectiveLen;
                }
                len -= e.length;
                data.removeFirst();
                pos = 0;
            }

            return totalRead - bytesToRead;
        }

        @Override
        public boolean isOpen() { return open.get(); }

        @Override
        public void close() { open.set(false); }
    }

    @Test
    public void testDataType() {
        final String ordinals    = "0000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000011111111111111111111111111111111111111111111111111111111222222223333333333333333333333333333333333333333333333333333333344444444";
        final String singleBytes = "1111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111111100000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000";

        StringBuilder ordinalsBuilder = new StringBuilder();
        StringBuilder singleBytesBuilder = new StringBuilder();

        for (int i = 0; i < 256; i++) {
            final byte b = (byte) i;
            ordinalsBuilder.append(DataType.type(b).ordinal());
            singleBytesBuilder.append(DataType.isSingleByte(b) ? 1 : 0);
        }

        assertEquals(ordinals, ordinalsBuilder.toString());
        assertEquals(singleBytes, singleBytesBuilder.toString());
    }

    @Test
    void testBufferViews() throws Throwable {
        final RLPItem item = RLP_STRICT.wrap(RLPEncoder.string(Strings.decode("k0WZ\0", UTF_8)));
        final int dataLen = item.dataLength;

        final ByteBuffer data = item.dataBuffer();

        assertEquals(0, data.position());

        assertEquals(dataLen, data.remaining());
        assertEquals('k', data.get());
        assertEquals('0', data.get());
        assertEquals('W', data.get());
        assertEquals('Z', data.get());
        assertEquals('\0', data.get());

        final ByteBuffer enc = item.encodingBuffer();
        assertEquals(item.encodingLength(), enc.remaining());
        assertEquals((byte) (0x80 + dataLen), enc.get());
        assertEquals('k', enc.get());

        assertEquals(dataLen, data.position());
        assertEquals(dataLen, data.limit());
        assertEquals('k', data.get(0));
        assertThrown(BufferUnderflowException.class, () -> {
            data.rewind();
            for(int i = 0; i <= dataLen; i++) {
                data.get();
            }
        });
        assertThrown(IndexOutOfBoundsException.class, () -> data.get(dataLen));
    }

    @Test
    void testReadOnlyBufs() throws Throwable {
        final RLPItem item = RLP_STRICT.wrap(RLPEncoder.string(Strings.decode("%+", UTF_8)));
        testReadOnlyBuf(item.dataBuffer());
        testReadOnlyBuf(item.encodingBuffer());
    }

    private static void testReadOnlyBuf(final ByteBuffer data) throws Throwable {
        data.clear();
        assertEquals(0, data.position());
        data.limit(1).flip();
        assertEquals(0, data.limit());

        assertThrown(IndexOutOfBoundsException.class, () -> data.get(-1));
        assertThrown(BufferUnderflowException.class, () -> data.get(new byte[1]));
        assertThrown(ReadOnlyBufferException.class, () -> data.put((byte) 0xff));
        assertThrown(ReadOnlyBufferException.class, data::compact);
        assertThrown(ReadOnlyBufferException.class, data::array);
        assertThrown(ReadOnlyBufferException.class, () -> data.put(0, (byte) 0));

        final ByteBuffer slice = data.slice();
        assertTrue(slice.isReadOnly());
        assertThrown(ReadOnlyBufferException.class, () -> slice.put((byte) 0));
        assertTrue(slice.isReadOnly());

        assertTrue(data.isReadOnly());
    }

    @Test
    public void testWrapBitsSingleByte() throws Throwable {
        assertThrown(IllegalArgumentException.class, "deserialized integers with leading zeroes are invalid; index: 0, len: 1", () -> roundTripWrapBits(new byte[] { 0x00 }));
        roundTripWrapBits(new byte[] { 0x00 }, true);
        roundTripWrapBits(new byte[] { 0x01 });
        roundTripWrapBits(new byte[] { 0x5A });
        roundTripWrapBits(new byte[] { 0x7F });
        roundTripWrapBits(new byte[] { (byte) 0x80 });
        roundTripWrapBits(new byte[] { (byte) 0xFF });
    }

    @Test
    public void testWrapBits() {
        final Random rand = TestUtils.seededRandom();
        for (int n = 0; n < 8; n++) {
            final byte[] data = new byte[n];
            rand.nextBytes(data);
            roundTripWrapBits(data);
        }
    }

    private static void roundTripWrapBits(byte[] data) {
        roundTripWrapBits(data, false);
    }

    private static void roundTripWrapBits(byte[] data, boolean lenient) {
        final byte[] array = new byte[data.length + 1];
        final ByteBuffer dest = ByteBuffer.wrap(array);

        RLPEncoder.putString(data, dest);
        final int len = dest.position();
        final byte[] expectedEnc = Arrays.copyOf(array, len);

        final long expected = Integers.getLong(array, 0, len, lenient);
        final RLPItem wrappedItem = RLP_STRICT.wrapBits(expected);

        assertArrayEquals(data, wrappedItem.data());
        final byte[] enc = wrappedItem.encoding();
        assertArrayEquals(expectedEnc, enc);
        assertEquals(expected, Integers.getLong(enc, 0, enc.length, lenient));
    }
}
