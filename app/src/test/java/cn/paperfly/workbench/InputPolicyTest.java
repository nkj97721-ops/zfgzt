package cn.paperfly.workbench;
import org.junit.Test;
import static org.junit.Assert.*;
public class InputPolicyTest {
 @Test public void systemActionsCannotCrossTheWindowBoundary(){for(int code:new int[]{0,3,4,5,6,24,25,26,27,79,85,91,164,187,219,223,224,10000})assertFalse("code "+code,InputPolicy.allowedKey(code));}
 @Test public void lettersNavigationAndModifiersRemainAvailable(){for(int code:new int[]{7,19,23,29,54,59,60,61,62,66,67,92,93,111,112,113,114,115,117,124,131,163,308,309,310,311})assertTrue("code "+code,InputPolicy.allowedKey(code));}
 @Test public void stylusAndCombinedPointerSourcesAreAllowed(){
  for(int source:new int[]{
          InputPolicy.SOURCE_TOUCHSCREEN,
          InputPolicy.SOURCE_MOUSE,
          InputPolicy.SOURCE_STYLUS,
          InputPolicy.SOURCE_BLUETOOTH_STYLUS,
          InputPolicy.SOURCE_TOUCHPAD,
          InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS,
          InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_BLUETOOTH_STYLUS,
          InputPolicy.SOURCE_TOUCHPAD | InputPolicy.SOURCE_STYLUS,
          InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS | InputPolicy.SOURCE_KEYBOARD,
          InputPolicy.SOURCE_BLUETOOTH_STYLUS | InputPolicy.SOURCE_KEYBOARD
  }) assertTrue("source 0x"+Integer.toHexString(source),InputPolicy.allowedPointerSource(source));
  assertEquals(InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS,
          InputPolicy.normalizedPointerSource(InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS | InputPolicy.SOURCE_KEYBOARD));
  assertEquals(InputPolicy.SOURCE_TOUCHSCREEN,
          InputPolicy.normalizedPointerSource(InputPolicy.SOURCE_TOUCHSCREEN));
 }
 @Test public void nonPointerAndDisallowedSourcesAreRejected(){
  for(int source:new int[]{
          0,
          InputPolicy.SOURCE_CLASS_POINTER,
          0x00000101, // SOURCE_KEYBOARD
          0x00010004, // SOURCE_TRACKBALL
          0x01000010, // SOURCE_JOYSTICK
          InputPolicy.SOURCE_TOUCHSCREEN | 0x00000101
  }) assertFalse("source 0x"+Integer.toHexString(source),InputPolicy.allowedPointerSource(source));
 }
}
