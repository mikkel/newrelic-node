import java.io.IOException;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.Arrays;

import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.CommandLineParser;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;
import org.apache.commons.cli.PosixParser;

/**
 * Created by: Matias Rege
 */
public class Monitor  {
		
    private static void receive(Socket socket, int maxLine, MonitorHandler handler) throws IOException {
        BufferedInputStream input = new BufferedInputStream(socket.getInputStream());
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int next;
        while ((next = input.read()) != -1) {
            if (next == '\n') {
                String message = line.toString("UTF-8");
                if (message.endsWith("\r")) {
                    message = message.substring(0, message.length() - 1);
                }
                handler.messageReceived(message);
                line.reset();
            } else {
                if (line.size() == maxLine) {
                    throw new IOException("Metric line exceeds configured buffer");
                }
                line.write(next);
            }
        }
    }

    private Monitor(CommandLine cmd) throws IOException {
        final int maxLine = Integer.parseInt(cmd.getOptionValue("buffer", "1024"));
        if (maxLine < 1) {
            throw new IllegalArgumentException("buffer must be positive");
        }
        final MonitorHandler handler = new MonitorHandler();
        if (cmd.hasOption("debug")) {
            handler.setDebug(Boolean.parseBoolean(cmd.getOptionValue("debug")));
        }
        if (cmd.hasOption("formatdate")) {
            handler.setFormatDate(cmd.getOptionValue("formatdate"));
        }

        int port = Integer.parseInt(cmd.getOptionValue("port", "9999"));
        ServerSocket listener = new ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"));
        ThreadPoolExecutor clients = new ThreadPoolExecutor(0, 32, 60L, TimeUnit.SECONDS,
            new SynchronousQueue<Runnable>());
        try {
            System.out.println("Listening on port " + port);
            while (true) {
                final Socket socket = listener.accept();
                try {
                    clients.execute(new Runnable() {
                        public void run() {
                            try {
                                handler.sessionCreated();
                                receive(socket, maxLine, handler);
                            } catch (IOException error) {
                                error.printStackTrace();
                            } finally {
                                try { socket.close(); } catch (IOException ignored) { }
                            }
                        }
                    });
                } catch (RejectedExecutionException busy) {
                    socket.close();
                }
            }
        } finally {
            listener.close();
            clients.shutdown();
        }
    }

	public static void main(String[] args) throws IOException, ParseException {
		// create Options object
		Options options = new Options();

		// add t option
		options.addOption("f", "formatdate",  true, "format date");
		options.addOption("b", "buffer", true, "buffer size");
		options.addOption("d", "debug", true, "debug mode");
		options.addOption("p", "port", true, "port");
				
		CommandLineParser parser = new PosixParser();
		CommandLine cmd = parser.parse( options, args);
		
		System.out.println("Iniciando monitor con parametros: "+Arrays.toString(args));
		new Monitor(cmd);
	}
}

