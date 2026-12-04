package org.chatsim.admin.web;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.chatsim.admin.AdminServices;

import java.io.IOException;
import java.util.Map;

/**
 *  GET /qr/png?u={userId}[&s=300]    the user's login QR code as PNG (points to {chat.publicUrl}/qr?t=TOKEN)
 *  GET /qr/cards/{sid}[?npc=1][&u=id] printable player cards, 8 per A4 page
 */
public class QrServlet extends AdminServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        AdminServices s = Web.svc(req);
        String[] p = Web.segments(req);
        if (p.length == 1 && p[0].equals("png")) {
            png(req, resp, s);
        } else if (p.length == 2 && p[0].equals("cards")) {
            long sid = Web.id(p[1]);
            Web.session(req, sid);
            req.setAttribute("cards", s.users.forCards(sid, Web.checked(req, "npc"), Web.optId(req.getParameter("u"))));
            req.setAttribute("appName", s.appName);
            req.setAttribute("chatUrl", s.chatPublicUrl);
            Web.view(req, resp, "cards");
        } else {
            throw new HttpError(404, "Not found");
        }
    }

    private void png(HttpServletRequest req, HttpServletResponse resp, AdminServices s) throws IOException {
        if (s.chatPublicUrl.isEmpty()) throw new HttpError(500, "chat.publicUrl is not set in the configuration file");
        Long uid = Web.optId(req.getParameter("u"));
        String token = uid == null ? null : s.users.token(uid);
        if (token == null) throw new HttpError(404, "This user has no QR login");
        int size = 300;
        if (req.getParameter("s") != null) size = Math.max(100, Math.min(800, (int) Web.id(req.getParameter("s"))));

        try {
            BitMatrix matrix = new QRCodeWriter().encode(s.chatPublicUrl + "/qr?t=" + token, BarcodeFormat.QR_CODE, size, size,
                    Map.of(EncodeHintType.MARGIN, 1, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
            resp.setContentType("image/png");
            resp.setHeader("Cache-Control", "no-store");
            MatrixToImageWriter.writeToStream(matrix, "PNG", resp.getOutputStream());
        } catch (WriterException e) {
            throw new HttpError(500, "Could not create the QR code");
        }
    }
}
