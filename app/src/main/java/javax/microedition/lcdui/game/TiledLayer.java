package javax.microedition.lcdui.game;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

public class TiledLayer extends Layer {
    private final int cols, rows;
    private final int[][] cells;
    private Image image;
    private int tileW, tileH, tileCount;
    private int[] anim = new int[8];
    private int animCount;

    public TiledLayer(int columns, int rows, Image image, int tileWidth, int tileHeight) {
        super(columns * tileWidth, rows * tileHeight);
        if (columns <= 0 || rows <= 0 || tileWidth <= 0 || tileHeight <= 0) throw new IllegalArgumentException();
        cols = columns; this.rows = rows;
        cells = new int[rows][columns];
        setStaticTileSet(image, tileWidth, tileHeight);
    }

    public void setStaticTileSet(Image image, int tileWidth, int tileHeight) {
        if (image == null) throw new NullPointerException();
        if (tileWidth <= 0 || tileHeight <= 0 || image.getWidth() % tileWidth != 0 || image.getHeight() % tileHeight != 0)
            throw new IllegalArgumentException();
        this.image = image; tileW = tileWidth; tileH = tileHeight;
        tileCount = (image.getWidth() / tileW) * (image.getHeight() / tileH);
        width = cols * tileW; height = rows * tileH;
        animCount = 0;
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) cells[r][c] = 0;
    }

    public int createAnimatedTile(int staticTileIndex) {
        if (staticTileIndex < 0 || staticTileIndex > tileCount) throw new IndexOutOfBoundsException();
        if (animCount + 1 >= anim.length) {
            int[] n = new int[anim.length * 2];
            System.arraycopy(anim, 0, n, 0, anim.length);
            anim = n;
        }
        animCount++;
        anim[animCount] = staticTileIndex;
        return -animCount;
    }

    public void setAnimatedTile(int animatedTileIndex, int staticTileIndex) {
        int i = -animatedTileIndex;
        if (i <= 0 || i > animCount) throw new IndexOutOfBoundsException();
        if (staticTileIndex < 0 || staticTileIndex > tileCount) throw new IndexOutOfBoundsException();
        anim[i] = staticTileIndex;
    }

    public int getAnimatedTile(int animatedTileIndex) {
        int i = -animatedTileIndex;
        if (i <= 0 || i > animCount) throw new IndexOutOfBoundsException();
        return anim[i];
    }

    public void setCell(int col, int row, int tileIndex) {
        if (col < 0 || col >= cols || row < 0 || row >= rows) throw new IndexOutOfBoundsException();
        if (tileIndex < 0 ? -tileIndex > animCount : tileIndex > tileCount) throw new IndexOutOfBoundsException();
        cells[row][col] = tileIndex;
    }

    public int getCell(int col, int row) {
        if (col < 0 || col >= cols || row < 0 || row >= rows) throw new IndexOutOfBoundsException();
        return cells[row][col];
    }

    public void fillCells(int col, int row, int numCols, int numRows, int tileIndex) {
        if (numCols < 0 || numRows < 0) throw new IllegalArgumentException();
        if (col < 0 || row < 0 || col + numCols > cols || row + numRows > rows) throw new IndexOutOfBoundsException();
        for (int r = row; r < row + numRows; r++) for (int c = col; c < col + numCols; c++) setCell(c, r, tileIndex);
    }

    public final int getCellWidth() { return tileW; }
    public final int getCellHeight() { return tileH; }
    public final int getColumns() { return cols; }
    public final int getRows() { return rows; }

    public final void paint(Graphics g) {
        if (!visible) return;
        int cx = g.getClipX(), cy = g.getClipY(), cw = g.getClipWidth(), ch = g.getClipHeight();
        int c0 = Math.max(0, (cx - x) / tileW), c1 = Math.min(cols - 1, (cx + cw - 1 - x) / tileW);
        int r0 = Math.max(0, (cy - y) / tileH), r1 = Math.min(rows - 1, (cy + ch - 1 - y) / tileH);
        if (cx - x < 0) c0 = 0;
        if (cy - y < 0) r0 = 0;
        int perRow = image.getWidth() / tileW;
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                int t = cells[r][c];
                if (t < 0) t = anim[-t];
                if (t == 0) continue;
                t--;
                int sx = (t % perRow) * tileW, sy = (t / perRow) * tileH;
                g.drawRegion(image, sx, sy, tileW, tileH, 0, x + c * tileW, y + r * tileH, Graphics.TOP | Graphics.LEFT);
            }
        }
    }
}
