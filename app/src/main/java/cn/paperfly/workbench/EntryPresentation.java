package cn.paperfly.workbench;

final class EntryPresentation {
    private EntryPresentation(){}
    static boolean hideHome(boolean autoPending,boolean fallbackReady,boolean routingStage,boolean serviceReady,
                            boolean activating){
        return routingStage||autoPending&&(!fallbackReady||serviceReady||activating);
    }
}
