package cn.paperfly.workbench.model;

/** Device-independent presentation preferences. Pixel positions and scroll offsets are runtime state. */
public final class WorkspaceStyle {
    public static final int CARDS_DEFAULT=0,CARDS_COMPACT=1,CARDS_ICONS=2;
    public static final WorkspaceStyle DEFAULT = new WorkspaceStyle(
            0xff141d2b, 0xff274049, 0xff162131, 112, 190, .19f,false,CARDS_DEFAULT,1f,"",0,true,true,false);
    public final int backgroundStart, backgroundMiddle, backgroundEnd;
    public final int portraitRailDp, landscapeRailDp;
    public final float maxRailFraction, primaryScale, aspectRatio;
    public final int cardMode;
    public final boolean railRight, compactCards;
    public final String backgroundUri;
    public final boolean wallpaperBackground;
    public final boolean topRailInPhonePortrait;
    public final boolean railHidden;
    public final boolean topRail;
    public enum RailEdge {
        SIDE, TOP, BOTTOM;

        public static RailEdge fromFlags(boolean top, boolean bottom) {
            if (top && bottom) throw new IllegalArgumentException("Conflicting rail positions");
            return top ? TOP : bottom ? BOTTOM : SIDE;
        }
    }
    public final RailEdge phonePortraitEdge, railEdge;

    public WorkspaceStyle(int start, int middle, int end, int portraitDp, int landscapeDp, float maxFraction) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,false,false,1f,"");
    }

    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,boolean compact,float primaryScale,String backgroundUri) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,right,compact,primaryScale,backgroundUri,0);
    }
    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,boolean compact,float primaryScale,String backgroundUri,float aspectRatio) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,right,compact,primaryScale,backgroundUri,aspectRatio,false);
    }
    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,boolean compact,float primaryScale,String backgroundUri,float aspectRatio,boolean wallpaperBackground) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,right,compact?CARDS_COMPACT:CARDS_DEFAULT,primaryScale,backgroundUri,aspectRatio,wallpaperBackground);
    }
    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,int cardMode,float primaryScale,String backgroundUri,float aspectRatio,boolean wallpaperBackground) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,right,cardMode,primaryScale,backgroundUri,aspectRatio,wallpaperBackground,true);
    }
    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,int cardMode,float primaryScale,String backgroundUri,float aspectRatio,boolean wallpaperBackground,boolean topRailInPhonePortrait) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,right,cardMode,primaryScale,backgroundUri,aspectRatio,wallpaperBackground,topRailInPhonePortrait,false);
    }
    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,int cardMode,float primaryScale,String backgroundUri,float aspectRatio,boolean wallpaperBackground,boolean topRailInPhonePortrait,boolean railHidden) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,right,cardMode,primaryScale,backgroundUri,aspectRatio,wallpaperBackground,topRailInPhonePortrait,railHidden,false);
    }
    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,int cardMode,float primaryScale,String backgroundUri,float aspectRatio,boolean wallpaperBackground,boolean topRailInPhonePortrait,boolean railHidden,boolean topRail) {
        this(start,middle,end,portraitDp,landscapeDp,maxFraction,right,cardMode,primaryScale,backgroundUri,
                aspectRatio,wallpaperBackground,RailEdge.fromFlags(topRailInPhonePortrait,false),railHidden,
                RailEdge.fromFlags(topRail,false));
    }
    public WorkspaceStyle(int start,int middle,int end,int portraitDp,int landscapeDp,float maxFraction,
                          boolean right,int cardMode,float primaryScale,String backgroundUri,float aspectRatio,
                          boolean wallpaperBackground,RailEdge phonePortraitEdge,boolean railHidden,RailEdge railEdge) {
        this.wallpaperBackground=wallpaperBackground;
        this.phonePortraitEdge=java.util.Objects.requireNonNull(phonePortraitEdge);
        this.railEdge=java.util.Objects.requireNonNull(railEdge);
        this.topRailInPhonePortrait=phonePortraitEdge==RailEdge.TOP;
        this.railHidden=railHidden;
        this.topRail=railEdge==RailEdge.TOP;
        if(!Float.isFinite(aspectRatio)||aspectRatio<0||aspectRatio>3)throw new IllegalArgumentException("Invalid aspect ratio");
        this.aspectRatio=aspectRatio;
        if(!Float.isFinite(primaryScale)||primaryScale<.6f||primaryScale>1f)throw new IllegalArgumentException("Invalid primary scale");
        if(cardMode<CARDS_DEFAULT||cardMode>CARDS_ICONS)throw new IllegalArgumentException("Invalid card mode");
        this.primaryScale=primaryScale;railRight=right;this.cardMode=cardMode;compactCards=cardMode==CARDS_COMPACT;
        this.backgroundUri=java.util.Objects.requireNonNull(backgroundUri);
        if(wallpaperBackground&&!backgroundUri.isEmpty())throw new IllegalArgumentException("Wallpaper and image are exclusive");
        if (portraitDp < 40 || portraitDp > 400 || landscapeDp < 40 || landscapeDp > 400
                || !Float.isFinite(maxFraction) || maxFraction < .1f || maxFraction > .4f)
            throw new IllegalArgumentException("Invalid rail dimensions");
        backgroundStart = start; backgroundMiddle = middle; backgroundEnd = end;
        portraitRailDp = portraitDp; landscapeRailDp = landscapeDp; maxRailFraction = maxFraction;
    }

    public WorkspaceStyle withRailHidden(boolean value) {
        return railHidden == value ? this : new WorkspaceStyle(backgroundStart, backgroundMiddle, backgroundEnd,
                portraitRailDp, landscapeRailDp, maxRailFraction, railRight, cardMode, primaryScale,
                backgroundUri, aspectRatio, wallpaperBackground, phonePortraitEdge, value, railEdge);
    }

    public WorkspaceStyle withRailPosition(boolean hidden, boolean topInPhonePortrait, boolean right) {
        return withRailPosition(hidden, RailEdge.fromFlags(topInPhonePortrait, false), right, railEdge);
    }

    public WorkspaceStyle withRailPosition(boolean hidden, boolean topInPhonePortrait, boolean right, boolean top) {
        return withRailPosition(hidden, RailEdge.fromFlags(topInPhonePortrait, false), right, RailEdge.fromFlags(top, false));
    }

    public RailEdge edgeFor(boolean phonePortrait) {
        return phonePortrait ? phonePortraitEdge : railEdge;
    }

    public WorkspaceStyle withRailPosition(boolean hidden, RailEdge portraitEdge, boolean right, RailEdge edge) {
        return railHidden == hidden && phonePortraitEdge == portraitEdge && railRight == right && railEdge == edge
                ? this : new WorkspaceStyle(backgroundStart, backgroundMiddle, backgroundEnd,
                portraitRailDp, landscapeRailDp, maxRailFraction, right, cardMode, primaryScale,
                backgroundUri, aspectRatio, wallpaperBackground, portraitEdge, hidden, edge);
    }

    public WorkspaceStyle withCardMode(int mode) {
        return cardMode == mode ? this : new WorkspaceStyle(backgroundStart, backgroundMiddle, backgroundEnd,
                portraitRailDp, landscapeRailDp, maxRailFraction, railRight, mode, primaryScale,
                backgroundUri, aspectRatio, wallpaperBackground, phonePortraitEdge, railHidden, railEdge);
    }

    public WorkspaceStyle withAspectRatio(float ratio) {
        return Math.abs(aspectRatio - ratio) < .001f ? this : new WorkspaceStyle(backgroundStart, backgroundMiddle, backgroundEnd,
                portraitRailDp, landscapeRailDp, maxRailFraction, railRight, cardMode, primaryScale,
                backgroundUri, ratio, wallpaperBackground, phonePortraitEdge, railHidden, railEdge);
    }

    public int[] backgroundColors() { return new int[]{backgroundStart, backgroundMiddle, backgroundEnd}; }
}
