package cn.paperfly.workbench.activation;

/** Manufacturer-specific guidance only; never changes system settings or disables authentication. */
final class AdbPrerequisites {
    static boolean needsChargingGuide(String manufacturer){return "HONOR".equalsIgnoreCase(manufacturer)||"HUAWEI".equalsIgnoreCase(manufacturer);}
    static boolean needsXiaomiSecurityGuide(String manufacturer){return "XIAOMI".equalsIgnoreCase(manufacturer)||"REDMI".equalsIgnoreCase(manufacturer)||"POCO".equalsIgnoreCase(manufacturer);}
    static boolean needsSecureInputGuide(String manufacturer){return needsXiaomiSecurityGuide(manufacturer);}
    static String connectionHint(String manufacturer,int usb,int wireless,int charging){
        if(wireless==0)return "系统无线调试已关闭，请开启后点“连接并继续”。";
        if(needsChargingGuide(manufacturer)&&(usb==0||charging==0))
            return "配对信息已保留。请在开发者选项开启“仅充电模式下允许 ADB 调试”和“USB 调试”，再关闭并重新开启“无线调试”，返回点“连接并继续”。无需连接电脑或重复配对。";
        if(needsXiaomiSecurityGuide(manufacturer))
            return "配对信息已保留，但尚未发现本机连接端口。小米 / MIUI 请在开发者选项开启“USB 调试”和“USB 调试（安全设置）”，关闭并重新开启“无线调试”，再点“连接并继续”；也可在高级选项填写系统显示的连接端口。";
        return "配对信息已保留，但尚未发现本机连接端口。请关闭并重新开启无线调试，再点“连接并继续”；也可在高级选项填写系统显示的连接端口。";
    }
    static String launchFailureHint(int exitCode,String output,boolean primaryUser){
        String text=output==null?"":output;
        if(exitCode==41||text.contains("Use a standard ADB shell")){
            if(text.contains("uid=0)")||text.contains("uid=0 ")||text.endsWith("uid=0"))
                return "当前无线调试以 Root 身份（UID 0）运行，无法通过普通 ADB 方式启动。请关闭开发者选项中的“Root 调试”或停用 ADB Root 模块后重试（Android 14+ 也可直接使用下方 Root 激活）。";
            return "当前 ADB Shell 不是标准 shell 身份（UID 2000），请关闭 Root 调试或使用标准无线调试后重试。";
        }
        if(exitCode==42||text.contains("OpenWorkbench is not installed")){
            if(!primaryUser)
                return "当前位于手机分身、应用双开或辅助用户空间，无线激活仅支持在主用户中安装并启动纸飞工作台。";
            return "本机包管理器未找到纸飞工作台安装包，请确认已在主用户正常安装后重试。";
        }
        if(exitCode==43||text.contains("app_process is unavailable"))
            return "当前系统缺少 app_process 运行环境，无法启动本机工作台服务。";
        return null;
    }
}
