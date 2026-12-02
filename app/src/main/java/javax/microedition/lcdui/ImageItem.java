package javax.microedition.lcdui;

public class ImageItem extends Item {
    public static final int LAYOUT_DEFAULT = 0, LAYOUT_LEFT = 1, LAYOUT_RIGHT = 2, LAYOUT_CENTER = 3;
    private Image image;
    private String altText;
    private int appearance;

    public ImageItem(String label, Image img, int layout, String altText) { this(label, img, layout, altText, PLAIN); }
    public ImageItem(String label, Image img, int layout, String altText, int appearanceMode) {
        super(label); image = img; this.altText = altText; appearance = appearanceMode; setLayout(layout);
    }
    public Image getImage() { return image; }
    public void setImage(Image i) { image = i; changed(); }
    public String getAltText() { return altText; }
    public void setAltText(String t) { altText = t; }
    public int getAppearanceMode() { return appearance; }
}
