package org.chatsim.chat.web;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import org.chatsim.chat.auth.Auth;
import org.chatsim.chat.auth.SessionUser;
import org.chatsim.chat.dto.Dto;
import org.chatsim.chat.service.ChatException;
import org.chatsim.chat.service.ChatServices;
import org.chatsim.chat.service.ImageData;
import org.chatsim.chat.util.Http;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * multipart/form-data uploads (multipart-config is in web.xml):
 *   POST /upload/image   fields: conv, cid (optional uuid), caption (optional), file
 *   POST /upload/avatar  field: file
 */
public class UploadServlet extends HttpServlet {

    private static final Set<String> AVATAR_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            SessionUser u = Auth.user(req);
            ChatServices s = ChatServices.get(getServletContext());
            String path = req.getPathInfo() == null ? "" : req.getPathInfo();

            if (path.equals("/image")) {
                ImageData img = readImage(req, s.maxImageBytes, null);
                long conv = Http.id(req.getParameter("conv"));
                Dto.Message m = s.chat.sendImage(u, conv, req.getParameter("cid"), req.getParameter("caption"), img);
                Http.json(resp, 200, m);
            } else if (path.equals("/avatar")) {
                ImageData img = readImage(req, s.maxAvatarBytes, AVATAR_TYPES);
                s.users.setAvatar(u.userId(), img.mime(), img.data());
                Http.json(resp, 200, s.users.profile(u.userId()));
            } else {
                throw new ChatException(404, "Unknown endpoint");
            }
        } catch (ChatException e) {
            Http.error(resp, e.status(), e.getMessage());
        } catch (IllegalStateException e) {       // container rejected the multipart request (too large)
            Http.error(resp, 413, "File too large");
        } catch (jakarta.servlet.ServletException e) {
            Http.error(resp, 400, "Bad upload");
        }
    }

    private static ImageData readImage(HttpServletRequest req, int maxBytes, Set<String> allowed)
            throws IOException, jakarta.servlet.ServletException {
        Part part = req.getPart("file");
        if (part == null || part.getSize() == 0) throw new ChatException(400, "No file");
        if (part.getSize() > maxBytes) throw new ChatException(413, "Image too large (max " + maxBytes / 1_000_000 + " MB)");
        byte[] data = part.getInputStream().readNBytes(maxBytes + 1);
        if (data.length > maxBytes) throw new ChatException(413, "Image too large");

        String mime = ImageSniffer.mime(data);
        if (mime == null || (allowed != null && !allowed.contains(mime))) {
            throw new ChatException(415, "Unsupported image type (JPEG, PNG, GIF or WebP)");
        }
        int[] dim = ImageSniffer.dimensions(data);
        return new ImageData(mime, cleanName(part.getSubmittedFileName()), data,
                dim == null ? null : dim[0], dim == null ? null : dim[1]);
    }

    private static String cleanName(String submitted) {
        if (submitted == null) return null;
        String n = submitted.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("\\p{Cntrl}", "").strip();
        if (n.isEmpty()) return null;
        return n.length() > 255 ? n.substring(0, 255) : n;
    }
}
