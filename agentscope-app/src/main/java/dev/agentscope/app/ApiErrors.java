package dev.agentscope.app;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import java.util.*;

@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(NoSuchElementException.class) ResponseEntity<Map<String,String>> missing(NoSuchElementException e) {return ResponseEntity.status(404).body(Map.of("message","Run or request not found"));}
    @ExceptionHandler(SecurityException.class) ResponseEntity<Map<String,String>> forbidden(SecurityException e) {return ResponseEntity.status(403).body(Map.of("message","This action is not permitted for the current user"));}
    @ExceptionHandler(IllegalArgumentException.class) ResponseEntity<Map<String,String>> bad(IllegalArgumentException e) {return ResponseEntity.badRequest().body(Map.of("message",Redaction.text(e.getMessage())));}
    @ExceptionHandler(IllegalStateException.class) ResponseEntity<Map<String,String>> unavailable(IllegalStateException e) {return ResponseEntity.status(503).body(Map.of("message",Redaction.text(e.getMessage())));}
}
